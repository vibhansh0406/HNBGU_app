-- CampusOne Phase 7 — Comprehensive Security Hardening Migration
-- Addresses confirmed audit findings from local PostgreSQL 15.20 inspection:
--   1. Revoke PUBLIC/anon EXECUTE on campusone_recover_owner_admin() + harden search_path = ''
--   2. Revoke PUBLIC/anon/authenticated EXECUTE on mirror trigger functions
--   3. Enforce active (non-suspended) user check via campusone_assert_active_user()
--   4. Bound batch/payload/parameter sizes on binary attendance & notice read RPCs
--   5. Prevent resource exhaustion via oversized JSON batches or unbounded text[] arrays
-- Safe, idempotent, preserves all existing authorized permissions & Phase 2-6 behavior.

-- =============================================================================
-- 1. Reusable Active-User Guard (Checks auth.uid() AND NOT profiles.is_suspended)
-- =============================================================================
CREATE OR REPLACE FUNCTION public.campusone_assert_active_user()
RETURNS uuid
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_uid uuid := auth.uid();
  v_suspended boolean;
BEGIN
  IF v_uid IS NULL THEN
    RAISE EXCEPTION 'Authentication required' USING ERRCODE = '28000';
  END IF;

  SELECT p.is_suspended INTO v_suspended
  FROM public.profiles p
  WHERE p.id = v_uid;

  IF NOT FOUND OR v_suspended IS DISTINCT FROM false THEN
    RAISE EXCEPTION 'Account suspended' USING ERRCODE = '42501';
  END IF;

  RETURN v_uid;
END $$;

REVOKE ALL ON FUNCTION public.campusone_assert_active_user() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.campusone_assert_active_user() TO authenticated, service_role;

-- =============================================================================
-- 2. Harden campusone_recover_owner_admin() (Least Privilege + search_path = '')
-- =============================================================================
CREATE OR REPLACE FUNCTION public.campusone_recover_owner_admin()
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_uid uuid := auth.uid();
  v_email text := public.campusone_caller_email();
BEGIN
  IF v_uid IS NULL OR v_uid <> 'b2b52ade-0fcc-4e1d-9c39-ca284789c960'::uuid THEN
    RETURN jsonb_build_object('ok', false, 'error', 'Owner identity required');
  END IF;

  INSERT INTO public.profiles (id, email, role, is_suspended, is_moderator_approved, created_at, updated_at)
  VALUES (
    v_uid,
    v_email,
    'SUPER_ADMIN',
    false,
    true,
    (extract(epoch from now()) * 1000)::bigint,
    (extract(epoch from now()) * 1000)::bigint
  )
  ON CONFLICT (id) DO UPDATE
    SET role = 'SUPER_ADMIN',
        is_suspended = false,
        is_moderator_approved = true,
        updated_at = (extract(epoch from now()) * 1000)::bigint;

  PERFORM public.campusone_audit('owner_recover_admin', 'profile', v_uid::text, '{}'::jsonb);
  RETURN jsonb_build_object('ok', true, 'role', 'SUPER_ADMIN');
END $$;

REVOKE ALL ON FUNCTION public.campusone_recover_owner_admin() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.campusone_recover_owner_admin() TO authenticated;

-- =============================================================================
-- 3. Revoke Direct EXECUTE on Compatibility Trigger Functions
-- =============================================================================
REVOKE ALL ON FUNCTION public.campusone_trg_mirror_attendance_log() FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION public.campusone_trg_mirror_notice_read() FROM PUBLIC, anon, authenticated;

-- All Android compact mutations must go through validated RPCs. The legacy
-- mirror triggers still execute their private internal helper as database owner.
CREATE OR REPLACE FUNCTION public.campusone_set_attendance_session(
  p_subject_id text, p_sem_key smallint, p_date_iso text,
  p_slot_id text, p_new_state smallint, p_note text DEFAULT ''
) RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_uid uuid := public.campusone_assert_active_user();
BEGIN
  IF p_subject_id IS NULL OR length(trim(p_subject_id)) NOT BETWEEN 1 AND 256
    OR p_sem_key IS NULL OR p_sem_key NOT BETWEEN 0 AND 2000
    OR p_date_iso IS NULL OR p_date_iso !~ '^[0-9]{4}-[0-9]{2}-[0-9]{2}$'
    OR p_slot_id IS NULL OR length(trim(p_slot_id)) NOT BETWEEN 1 AND 64
    OR p_new_state IS NULL OR p_new_state NOT BETWEEN 0 AND 3
    OR length(coalesce(p_note, '')) > 500 THEN
    RAISE EXCEPTION 'Invalid attendance session parameters' USING ERRCODE = '22023';
  END IF;
  RETURN public.campusone_upsert_attendance_session_internal(
    v_uid, p_subject_id, p_sem_key, p_date_iso, p_slot_id, p_new_state, coalesce(p_note, '')
  );
END $$;

-- =============================================================================
-- 4. Harden campusone_set_attendance_batch (Max 200 Entries, Note Cap, Active User)
-- =============================================================================
CREATE OR REPLACE FUNCTION public.campusone_set_attendance_batch(p_entries jsonb)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_uid uuid := public.campusone_assert_active_user();
  v_item jsonb;
  v_len int;
  v_applied int := 0;
  v_note text;
BEGIN
  IF p_entries IS NULL OR jsonb_typeof(p_entries) <> 'array' THEN
    RETURN jsonb_build_object('applied', 0);
  END IF;

  v_len := jsonb_array_length(p_entries);
  IF v_len > 200 THEN
    RAISE EXCEPTION 'Attendance batch exceeds maximum size of 200 entries' USING ERRCODE = '22023';
  END IF;

  FOR v_item IN SELECT * FROM jsonb_array_elements(p_entries) LOOP
    IF jsonb_typeof(v_item) <> 'object' THEN
      RAISE EXCEPTION 'Each attendance entry must be a JSON object' USING ERRCODE = '22023';
    END IF;
    v_note := coalesce(v_item->>'note', '');
    PERFORM public.campusone_set_attendance_session(
      v_item->>'subject_id',
      coalesce((v_item->>'sem_key')::smallint, 262::smallint),
      v_item->>'date_iso',
      coalesce(v_item->>'slot_id', 'default'),
      (v_item->>'state')::smallint,
      v_note
    );
    v_applied := v_applied + 1;
  END LOOP;

  RETURN jsonb_build_object('applied', v_applied);
END $$;

-- =============================================================================
-- 5. Harden campusone_set_attendance_slot (Bounds + Active User + Note Cap)
-- =============================================================================
CREATE OR REPLACE FUNCTION public.campusone_set_attendance_slot(
  p_subject_idx smallint,
  p_sem_key smallint,
  p_slot_idx smallint,
  p_new_state smallint,
  p_note text DEFAULT ''::text
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_uid uuid := public.campusone_assert_active_user();
  v_byte_idx int;
  v_shift int;
  v_mask int;
  v_cur_byte int;
  v_old_state int;
  v_new_byte int;
  v_slots bytea;
  v_present int;
  v_total int;
  v_ver int;
  v_need_bytes int;
  v_clean_note text := left(coalesce(trim(p_note), ''), 500);
BEGIN
  IF p_subject_idx IS NULL OR p_subject_idx < 0 OR p_subject_idx > 1000 THEN
    RAISE EXCEPTION 'subject_idx out of range (0..1000)' USING ERRCODE = '22023';
  END IF;
  IF p_sem_key IS NULL OR p_sem_key < 0 OR p_sem_key > 2000 THEN
    RAISE EXCEPTION 'sem_key out of range (0..2000)' USING ERRCODE = '22023';
  END IF;
  IF p_slot_idx IS NULL OR p_slot_idx < 0 OR p_slot_idx >= 1024 THEN
    RAISE EXCEPTION 'slot_idx out of range (0..1023)' USING ERRCODE = '22023';
  END IF;
  IF p_new_state IS NULL OR p_new_state < 0 OR p_new_state > 3 THEN
    RAISE EXCEPTION 'new_state must be 0..3' USING ERRCODE = '22023';
  END IF;

  v_byte_idx := p_slot_idx / 4;
  v_shift := (p_slot_idx % 4) * 2;
  v_mask := ~(3 << v_shift) & 255;

  SELECT slots, present_cnt, total_cnt, version
    INTO v_slots, v_present, v_total, v_ver
  FROM public.attendance_bitmaps
  WHERE user_id = v_uid AND subject_idx = p_subject_idx AND sem_key = p_sem_key
  FOR UPDATE;

  IF NOT FOUND THEN
    v_slots := decode(repeat('00', 32), 'hex');
    v_present := 0; v_total := 0; v_ver := 0;
  END IF;

  IF v_byte_idx >= octet_length(v_slots) THEN
    v_need_bytes := (((v_byte_idx / 32) + 1) * 32);
    IF v_need_bytes > 256 THEN
      RAISE EXCEPTION 'bitmap exceeds 256-byte limit' USING ERRCODE = '22023';
    END IF;
    v_slots := v_slots || decode(repeat('00', v_need_bytes - octet_length(v_slots)), 'hex');
  END IF;

  v_cur_byte := get_byte(v_slots, v_byte_idx);
  v_old_state := (v_cur_byte >> v_shift) & 3;

  IF v_old_state = p_new_state AND v_clean_note = '' THEN
    RETURN jsonb_build_object('version', v_ver, 'present_cnt', v_present, 'total_cnt', v_total, 'changed', false);
  END IF;

  v_new_byte := (v_cur_byte & v_mask) | ((p_new_state & 3) << v_shift);
  v_slots := set_byte(v_slots, v_byte_idx, v_new_byte);

  IF v_old_state IN (1, 2) THEN v_total := v_total - 1; END IF;
  IF v_old_state = 2 THEN v_present := v_present - 1; END IF;
  IF p_new_state IN (1, 2) THEN v_total := v_total + 1; END IF;
  IF p_new_state = 2 THEN v_present := v_present + 1; END IF;

  v_ver := v_ver + 1;

  INSERT INTO public.attendance_bitmaps (
    user_id, subject_idx, sem_key, slots, present_cnt, total_cnt, version, updated_at
  ) VALUES (
    v_uid, p_subject_idx, p_sem_key, v_slots, greatest(0, v_present), greatest(0, v_total), v_ver,
    (extract(epoch from now()) * 1000)::bigint
  )
  ON CONFLICT (user_id, subject_idx, sem_key) DO UPDATE SET
    slots = EXCLUDED.slots,
    present_cnt = EXCLUDED.present_cnt,
    total_cnt = EXCLUDED.total_cnt,
    version = EXCLUDED.version,
    updated_at = EXCLUDED.updated_at;

  RETURN jsonb_build_object(
    'version', v_ver,
    'present_cnt', greatest(0, v_present),
    'total_cnt', greatest(0, v_total),
    'changed', true
  );
END $$;

-- =============================================================================
-- 6. Harden campusone_mark_notices_read (Max 500 IDs, Max 256 Chars, Active User)
-- =============================================================================
CREATE OR REPLACE FUNCTION public.campusone_mark_notices_read(p_notice_ids text[])
RETURNS integer
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_uid uuid := public.campusone_assert_active_user();
  v_now bigint := (extract(epoch from now()) * 1000)::bigint;
  v_total int := 0;
BEGIN
  IF coalesce(array_length(p_notice_ids, 1), 0) > 500 THEN
    RAISE EXCEPTION 'Notice read batch exceeds maximum size of 500 IDs' USING ERRCODE = '22023';
  END IF;

  IF EXISTS (SELECT 1 FROM unnest(coalesce(p_notice_ids, '{}'::text[])) AS id WHERE length(trim(id)) > 256) THEN
    RAISE EXCEPTION 'Notice ID exceeds 256 characters' USING ERRCODE = '22023';
  END IF;

  WITH cleaned AS (
    SELECT DISTINCT left(trim(id), 256) AS nid,
           public.campusone_notice_bucket(left(trim(id), 256)) AS b
    FROM unnest(coalesce(p_notice_ids, '{}'::text[])) AS id
    WHERE trim(coalesce(id, '')) <> '' AND length(trim(id)) <= 256
  ), grouped AS (
    SELECT b, array_agg(nid ORDER BY nid) AS ids
    FROM cleaned
    GROUP BY b
  ), upserted AS (
    INSERT INTO public.notice_reads_buckets (user_id, bucket_id, read_ids, updated_at)
    SELECT v_uid, b, ids, v_now FROM grouped
    ON CONFLICT (user_id, bucket_id) DO UPDATE SET
      read_ids = (
        SELECT coalesce(array_agg(DISTINCT x ORDER BY x), '{}'::text[])
        FROM unnest(notice_reads_buckets.read_ids || EXCLUDED.read_ids) AS x
      ),
      updated_at = EXCLUDED.updated_at
    RETURNING bucket_id
  )
  SELECT coalesce(sum(coalesce(array_length(read_ids, 1), 0)), 0)::int
    INTO v_total
  FROM public.notice_reads_buckets
  WHERE user_id = v_uid;

  RETURN v_total;
END $$;

-- =============================================================================
-- 7. Harden campusone_unmark_notice_read (Active User + Length Cap)
-- =============================================================================
CREATE OR REPLACE FUNCTION public.campusone_unmark_notice_read(p_notice_id text)
RETURNS integer
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_uid uuid := public.campusone_assert_active_user();
  v_clean text := trim(coalesce(p_notice_id, ''));
  v_bucket smallint;
  v_count int := 0;
BEGIN
  IF v_clean = '' THEN RETURN 0; END IF;
  IF length(v_clean) > 256 THEN
    RAISE EXCEPTION 'notice_id exceeds 256 characters' USING ERRCODE = '22023';
  END IF;
  v_bucket := public.campusone_notice_bucket(v_clean);

  UPDATE public.notice_reads_buckets
  SET read_ids = array_remove(read_ids, v_clean),
      updated_at = (extract(epoch from now()) * 1000)::bigint
  WHERE user_id = v_uid AND bucket_id = v_bucket;

  DELETE FROM public.notice_reads
  WHERE user_id = v_uid AND notice_id::text = v_clean;

  SELECT coalesce(sum(coalesce(array_length(read_ids, 1), 0)), 0)::int
    INTO v_count
  FROM public.notice_reads_buckets
  WHERE user_id = v_uid;

  RETURN v_count;
END $$;

-- Hosted legacy read receipts have UUID notice IDs and no DELETE policy.
-- Allow only the caller's own receipt to be deleted by either sync path.
DROP POLICY IF EXISTS notice_reads_delete_own ON public.notice_reads;
CREATE POLICY notice_reads_delete_own ON public.notice_reads FOR DELETE TO authenticated
  USING (user_id = (SELECT auth.uid()));

-- Close alternate mutation routes: the new compact tables do not need direct
-- client DML. SELECT remains owner-scoped; service/admin scripts and trigger
-- owners can still perform controlled backfill and legacy mirrors.
REVOKE INSERT, UPDATE, DELETE, TRUNCATE, REFERENCES, TRIGGER ON
  public.attendance_bitmaps, public.attendance_subject_map, public.attendance_journal,
  public.notice_reads_buckets, public.notice_reads_compact FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION public.campusone_upsert_attendance_session_internal(uuid, text, smallint, text, text, smallint, text) FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION public.campusone_set_attendance_session(text, smallint, text, text, smallint, text) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.campusone_set_attendance_batch(jsonb) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.campusone_set_attendance_slot(smallint, smallint, smallint, smallint, text) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.campusone_mark_notices_read(text[]) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.campusone_unmark_notice_read(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.campusone_set_attendance_session(text, smallint, text, text, smallint, text) TO authenticated;
GRANT EXECUTE ON FUNCTION public.campusone_set_attendance_batch(jsonb) TO authenticated;
GRANT EXECUTE ON FUNCTION public.campusone_set_attendance_slot(smallint, smallint, smallint, smallint, text) TO authenticated;
GRANT EXECUTE ON FUNCTION public.campusone_mark_notices_read(text[]) TO authenticated;
GRANT EXECUTE ON FUNCTION public.campusone_unmark_notice_read(text) TO authenticated;

-- For read-only compact data, a restrictive active-profile guard cannot be
-- bypassed by a permissive own-row policy. The helper runs once per statement.
DO $$
DECLARE t text;
BEGIN
  FOREACH t IN ARRAY ARRAY['attendance_bitmaps','attendance_subject_map','attendance_journal','notice_reads_buckets','notice_reads_compact'] LOOP
    EXECUTE format('DROP POLICY IF EXISTS compact_active_user ON public.%I',t);
    EXECUTE format('CREATE POLICY compact_active_user ON public.%I AS RESTRICTIVE FOR SELECT TO authenticated USING (user_id = (SELECT public.campusone_assert_active_user()))',t);
  END LOOP;
END $$;
