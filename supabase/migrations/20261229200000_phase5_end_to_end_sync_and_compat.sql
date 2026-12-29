-- ============================================================================
-- CampusOne Phase 5 — End-to-End Sync, Lossless Binary Attendance (>128 slots),
-- Bucketed Notice Read-State, and Legacy Client Compatibility Triggers
-- Additive & non-destructive (zero breaking changes for installed clients).
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 1. Upgrade attendance_bitmaps for lossless per-session parity & >128 sessions
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.attendance_subject_map (
  user_id uuid NOT NULL,
  subject_id text NOT NULL,
  subject_idx smallint NOT NULL,
  PRIMARY KEY (user_id, subject_id),
  UNIQUE (user_id, subject_idx)
);

ALTER TABLE public.attendance_subject_map ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS attendance_subject_map_own ON public.attendance_subject_map;
CREATE POLICY attendance_subject_map_own
  ON public.attendance_subject_map
  FOR ALL TO authenticated
  USING (user_id = (SELECT auth.uid()))
  WITH CHECK (user_id = (SELECT auth.uid()));

GRANT SELECT, INSERT, UPDATE ON public.attendance_subject_map TO authenticated;
GRANT USAGE, SELECT ON SEQUENCE public.attendance_journal_id_seq TO authenticated;

-- Lift bitmap ceiling from 128 bytes (512 slots) to 256 bytes (1,024 slots/subject/sem)
ALTER TABLE public.attendance_bitmaps
  DROP CONSTRAINT IF EXISTS attendance_bitmaps_len_chk;
ALTER TABLE public.attendance_bitmaps
  ADD CONSTRAINT attendance_bitmaps_len_chk CHECK (octet_length(slots) BETWEEN 32 AND 256);

-- Add lossless per-session date offsets (2 bytes/slot) and slot keys (multi-class/day)
ALTER TABLE public.attendance_bitmaps
  ADD COLUMN IF NOT EXISTS base_epoch_day integer NOT NULL DEFAULT 20454,
  ADD COLUMN IF NOT EXISTS slot_day_offsets smallint[] NOT NULL DEFAULT '{}'::smallint[],
  ADD COLUMN IF NOT EXISTS slot_keys text[] NOT NULL DEFAULT '{}'::text[];

-- Upgrade campusone_set_attendance_slot to support up to 1,024 slots (auto-growing bytea)
CREATE OR REPLACE FUNCTION public.campusone_set_attendance_slot(
  p_subject_idx smallint,
  p_sem_key smallint,
  p_slot_idx smallint,
  p_new_state smallint,
  p_note text DEFAULT ''
) RETURNS jsonb
LANGUAGE plpgsql
SECURITY INVOKER
SET search_path = pg_catalog, public
AS $$
DECLARE
  v_uid uuid := auth.uid();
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
BEGIN
  IF v_uid IS NULL THEN
    RAISE EXCEPTION 'Authentication required' USING ERRCODE = '28000';
  END IF;
  IF p_slot_idx < 0 OR p_slot_idx >= 1024 THEN
    RAISE EXCEPTION 'slot_idx out of range (0..1023)' USING ERRCODE = '22023';
  END IF;
  IF p_new_state < 0 OR p_new_state > 3 THEN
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

  -- Dynamically grow bitmap in 32-byte chunks if subject exceeds 128 sessions
  IF v_byte_idx >= octet_length(v_slots) THEN
    v_need_bytes := (((v_byte_idx / 32) + 1) * 32);
    v_slots := v_slots || decode(repeat('00', v_need_bytes - octet_length(v_slots)), 'hex');
  END IF;

  v_cur_byte := get_byte(v_slots, v_byte_idx);
  v_old_state := (v_cur_byte >> v_shift) & 3;

  IF v_old_state = p_new_state AND coalesce(trim(p_note), '') = '' THEN
    RETURN jsonb_build_object('version', v_ver, 'present_cnt', v_present, 'total_cnt', v_total, 'changed', false);
  END IF;

  v_new_byte := (v_cur_byte & v_mask) | ((p_new_state & 3) << v_shift);
  v_slots := set_byte(v_slots, v_byte_idx, v_new_byte);

  IF v_old_state IN (1, 2) THEN v_total := v_total - 1; END IF;
  IF v_old_state = 2 THEN v_present := v_present - 1; END IF;
  IF p_new_state IN (1, 2) THEN v_total := v_total + 1; END IF;
  IF p_new_state = 2 THEN v_present := v_present + 1; END IF;

  INSERT INTO public.attendance_bitmaps (user_id, subject_idx, sem_key, slots, present_cnt, total_cnt, version, updated_at)
  VALUES (v_uid, p_subject_idx, p_sem_key, v_slots, v_present, v_total, v_ver + 1, (extract(epoch from now()) * 1000)::bigint)
  ON CONFLICT (user_id, subject_idx, sem_key)
  DO UPDATE SET
    slots = EXCLUDED.slots,
    present_cnt = EXCLUDED.present_cnt,
    total_cnt = EXCLUDED.total_cnt,
    version = EXCLUDED.version,
    updated_at = EXCLUDED.updated_at;

  IF v_old_state <> 0 OR coalesce(trim(p_note), '') <> '' THEN
    INSERT INTO public.attendance_journal (user_id, subject_idx, sem_key, slot_idx, prev_state, new_state, note)
    VALUES (v_uid, p_subject_idx, p_sem_key, p_slot_idx, v_old_state, p_new_state, left(coalesce(p_note, ''), 240));
  END IF;

  RETURN jsonb_build_object('version', v_ver + 1, 'present_cnt', v_present, 'total_cnt', v_total, 'changed', true);
END $$;

-- Internal helper usable by both RPCs and legacy-compatibility trigger
CREATE OR REPLACE FUNCTION public.campusone_upsert_attendance_session_internal(
  p_uid uuid,
  p_subject_id text,
  p_sem_key smallint,
  p_date_iso text,
  p_slot_id text,
  p_new_state smallint,
  p_note text DEFAULT ''
) RETURNS jsonb
LANGUAGE plpgsql
SECURITY INVOKER
SET search_path = pg_catalog, public
AS $$
DECLARE
  v_subject_idx smallint;
  v_slots bytea;
  v_offsets smallint[];
  v_keys text[];
  v_base_day int;
  v_epoch_day int;
  v_day_offset smallint;
  v_present int;
  v_total int;
  v_ver int;
  v_slot_idx int := -1;
  v_i int;
  v_byte_idx int;
  v_shift int;
  v_mask int;
  v_cur_byte int;
  v_old_state int;
  v_new_byte int;
  v_need_bytes int;
  v_clean_slot text := coalesce(nullif(trim(p_slot_id), ''), 'default');
BEGIN
  IF p_new_state < 0 OR p_new_state > 3 THEN
    RAISE EXCEPTION 'new_state must be 0..3' USING ERRCODE = '22023';
  END IF;

  -- Resolve or deterministically allocate subject_idx for (user_id, subject_id)
  SELECT subject_idx INTO v_subject_idx
  FROM public.attendance_subject_map
  WHERE user_id = p_uid AND subject_id = p_subject_id;

  IF NOT FOUND THEN
    PERFORM pg_advisory_xact_lock(hashtext('att_subj_' || p_uid::text));
    SELECT subject_idx INTO v_subject_idx
    FROM public.attendance_subject_map
    WHERE user_id = p_uid AND subject_id = p_subject_id;
    IF NOT FOUND THEN
      SELECT coalesce(max(subject_idx) + 1, 0)::smallint INTO v_subject_idx
      FROM public.attendance_subject_map
      WHERE user_id = p_uid;
      INSERT INTO public.attendance_subject_map (user_id, subject_id, subject_idx)
      VALUES (p_uid, p_subject_id, v_subject_idx)
      ON CONFLICT (user_id, subject_id) DO NOTHING;
      SELECT subject_idx INTO v_subject_idx
      FROM public.attendance_subject_map
      WHERE user_id = p_uid AND subject_id = p_subject_id;
    END IF;
  END IF;

  v_epoch_day := (p_date_iso::date - DATE '1970-01-01');

  SELECT slots, base_epoch_day, slot_day_offsets, slot_keys, present_cnt, total_cnt, version
    INTO v_slots, v_base_day, v_offsets, v_keys, v_present, v_total, v_ver
  FROM public.attendance_bitmaps
  WHERE user_id = p_uid AND subject_idx = v_subject_idx AND sem_key = p_sem_key
  FOR UPDATE;

  IF NOT FOUND THEN
    v_slots := decode(repeat('00', 32), 'hex');
    v_base_day := 20454;
    v_offsets := '{}'::smallint[];
    v_keys := '{}'::text[];
    v_present := 0; v_total := 0; v_ver := 0;
  END IF;

  v_day_offset := (v_epoch_day - v_base_day)::smallint;

  -- Find existing slot for exact (date_iso, slot_id)
  FOR v_i IN 1..coalesce(array_length(v_offsets, 1), 0) LOOP
    IF v_offsets[v_i] = v_day_offset AND v_keys[v_i] = v_clean_slot THEN
      v_slot_idx := v_i - 1;
      EXIT;
    END IF;
  END LOOP;

  -- Allocate next slot if not found
  IF v_slot_idx = -1 THEN
    v_slot_idx := coalesce(array_length(v_offsets, 1), 0);
    IF v_slot_idx >= 1024 THEN
      RAISE EXCEPTION 'Maximum 1024 sessions per subject/semester reached' USING ERRCODE = '22023';
    END IF;
    v_offsets := array_append(v_offsets, v_day_offset);
    v_keys := array_append(v_keys, v_clean_slot);
  END IF;

  v_byte_idx := v_slot_idx / 4;
  v_shift := (v_slot_idx % 4) * 2;
  v_mask := ~(3 << v_shift) & 255;

  IF v_byte_idx >= octet_length(v_slots) THEN
    v_need_bytes := (((v_byte_idx / 32) + 1) * 32);
    v_slots := v_slots || decode(repeat('00', v_need_bytes - octet_length(v_slots)), 'hex');
  END IF;

  v_cur_byte := get_byte(v_slots, v_byte_idx);
  v_old_state := (v_cur_byte >> v_shift) & 3;

  IF v_old_state = p_new_state AND coalesce(trim(p_note), '') = '' THEN
    RETURN jsonb_build_object(
      'subject_idx', v_subject_idx,
      'slot_idx', v_slot_idx,
      'version', v_ver,
      'present_cnt', v_present,
      'total_cnt', v_total,
      'changed', false
    );
  END IF;

  v_new_byte := (v_cur_byte & v_mask) | ((p_new_state & 3) << v_shift);
  v_slots := set_byte(v_slots, v_byte_idx, v_new_byte);

  IF v_old_state IN (1, 2) THEN v_total := v_total - 1; END IF;
  IF v_old_state = 2 THEN v_present := v_present - 1; END IF;
  IF p_new_state IN (1, 2) THEN v_total := v_total + 1; END IF;
  IF p_new_state = 2 THEN v_present := v_present + 1; END IF;

  INSERT INTO public.attendance_bitmaps (
    user_id, subject_idx, sem_key, slots, base_epoch_day, slot_day_offsets, slot_keys,
    present_cnt, total_cnt, version, updated_at
  )
  VALUES (
    p_uid, v_subject_idx, p_sem_key, v_slots, v_base_day, v_offsets, v_keys,
    v_present, v_total, v_ver + 1, (extract(epoch from now()) * 1000)::bigint
  )
  ON CONFLICT (user_id, subject_idx, sem_key)
  DO UPDATE SET
    slots = EXCLUDED.slots,
    slot_day_offsets = EXCLUDED.slot_day_offsets,
    slot_keys = EXCLUDED.slot_keys,
    present_cnt = EXCLUDED.present_cnt,
    total_cnt = EXCLUDED.total_cnt,
    version = EXCLUDED.version,
    updated_at = EXCLUDED.updated_at;

  IF v_old_state <> 0 OR coalesce(trim(p_note), '') <> '' THEN
    INSERT INTO public.attendance_journal (user_id, subject_idx, sem_key, slot_idx, prev_state, new_state, note)
    VALUES (p_uid, v_subject_idx, p_sem_key, v_slot_idx::smallint, v_old_state::smallint, p_new_state, left(coalesce(p_note, ''), 240));
  END IF;

  RETURN jsonb_build_object(
    'subject_idx', v_subject_idx,
    'slot_idx', v_slot_idx,
    'version', v_ver + 1,
    'present_cnt', v_present,
    'total_cnt', v_total,
    'changed', true
  );
END $$;

-- Authenticated single-session RPC
CREATE OR REPLACE FUNCTION public.campusone_set_attendance_session(
  p_subject_id text,
  p_sem_key smallint,
  p_date_iso text,
  p_slot_id text,
  p_new_state smallint,
  p_note text DEFAULT ''
) RETURNS jsonb
LANGUAGE plpgsql
SECURITY INVOKER
SET search_path = pg_catalog, public
AS $$
DECLARE
  v_uid uuid := auth.uid();
BEGIN
  IF v_uid IS NULL THEN
    RAISE EXCEPTION 'Authentication required' USING ERRCODE = '28000';
  END IF;
  RETURN public.campusone_upsert_attendance_session_internal(
    v_uid, p_subject_id, p_sem_key, p_date_iso, p_slot_id, p_new_state, p_note
  );
END $$;

REVOKE ALL ON FUNCTION public.campusone_set_attendance_session(text, smallint, text, text, smallint, text) FROM public, anon;
GRANT EXECUTE ON FUNCTION public.campusone_set_attendance_session(text, smallint, text, text, smallint, text) TO authenticated;

-- Authenticated batch RPC (1 roundtrip for offline sync / markAttendanceBatch)
CREATE OR REPLACE FUNCTION public.campusone_set_attendance_batch(p_entries jsonb)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY INVOKER
SET search_path = pg_catalog, public
AS $$
DECLARE
  v_uid uuid := auth.uid();
  v_item jsonb;
  v_applied int := 0;
BEGIN
  IF v_uid IS NULL THEN
    RAISE EXCEPTION 'Authentication required' USING ERRCODE = '28000';
  END IF;
  IF p_entries IS NULL OR jsonb_typeof(p_entries) <> 'array' THEN
    RETURN jsonb_build_object('applied', 0);
  END IF;
  FOR v_item IN SELECT * FROM jsonb_array_elements(p_entries) LOOP
    PERFORM public.campusone_upsert_attendance_session_internal(
      v_uid,
      v_item->>'subject_id',
      coalesce((v_item->>'sem_key')::smallint, 262::smallint),
      v_item->>'date_iso',
      coalesce(v_item->>'slot_id', 'default'),
      (v_item->>'state')::smallint,
      coalesce(v_item->>'note', '')
    );
    v_applied := v_applied + 1;
  END LOOP;
  RETURN jsonb_build_object('applied', v_applied);
END $$;

REVOKE ALL ON FUNCTION public.campusone_set_attendance_batch(jsonb) FROM public, anon;
GRANT EXECUTE ON FUNCTION public.campusone_set_attendance_batch(jsonb) TO authenticated;

-- Authenticated compact restore RPC (reconstructs full per-session history on new device)
CREATE OR REPLACE FUNCTION public.campusone_get_attendance_snapshot()
RETURNS jsonb
LANGUAGE sql
STABLE
SECURITY INVOKER
SET search_path = pg_catalog, public
AS $$
  WITH latest_notes AS (
    SELECT DISTINCT ON (subject_idx, sem_key, slot_idx)
      subject_idx, sem_key, slot_idx, note
    FROM public.attendance_journal
    WHERE user_id = auth.uid() AND note <> ''
    ORDER BY subject_idx, sem_key, slot_idx, id DESC
  )
  SELECT coalesce(jsonb_agg(jsonb_build_object(
    'subject_id', m.subject_id,
    'subject_idx', b.subject_idx,
    'sem_key', b.sem_key,
    'base_epoch_day', b.base_epoch_day,
    'slots_b64', replace(encode(b.slots, 'base64'), E'\n', ''),
    'slot_day_offsets', b.slot_day_offsets,
    'slot_keys', b.slot_keys,
    'present_cnt', b.present_cnt,
    'total_cnt', b.total_cnt,
    'version', b.version,
    'updated_at', b.updated_at,
    'notes', coalesce((
      SELECT jsonb_object_agg(ln.slot_idx::text, ln.note)
      FROM latest_notes ln
      WHERE ln.subject_idx = b.subject_idx AND ln.sem_key = b.sem_key
    ), '{}'::jsonb)
  ) ORDER BY b.sem_key, b.subject_idx), '[]'::jsonb)
  FROM public.attendance_bitmaps b
  JOIN public.attendance_subject_map m
    ON m.user_id = b.user_id AND m.subject_idx = b.subject_idx
  WHERE b.user_id = auth.uid();
$$;

REVOKE ALL ON FUNCTION public.campusone_get_attendance_snapshot() FROM public, anon;
GRANT EXECUTE ON FUNCTION public.campusone_get_attendance_snapshot() TO authenticated;

-- ----------------------------------------------------------------------------
-- 2. Bucketed Notice Read-State (64 hash buckets/user — 40x lower WAL at 10k)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.notice_reads_buckets (
  user_id uuid NOT NULL,
  bucket_id smallint NOT NULL CHECK (bucket_id BETWEEN 0 AND 63),
  read_ids text[] NOT NULL DEFAULT '{}'::text[],
  updated_at bigint NOT NULL DEFAULT (extract(epoch from now()) * 1000)::bigint,
  PRIMARY KEY (user_id, bucket_id)
);

ALTER TABLE public.notice_reads_buckets ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS notice_reads_buckets_own ON public.notice_reads_buckets;
CREATE POLICY notice_reads_buckets_own
  ON public.notice_reads_buckets
  FOR ALL TO authenticated
  USING (user_id = (SELECT auth.uid()))
  WITH CHECK (user_id = (SELECT auth.uid()));

GRANT SELECT, INSERT, UPDATE, DELETE ON public.notice_reads_buckets TO authenticated;

ALTER TABLE public.notice_reads_buckets SET (
  autovacuum_vacuum_scale_factor = 0.05,
  autovacuum_analyze_scale_factor = 0.02
);

-- Migrate any existing rows from notice_reads_compact into notice_reads_buckets
INSERT INTO public.notice_reads_buckets (user_id, bucket_id, read_ids, updated_at)
SELECT
  c.user_id,
  (hashtext(nid) & 63)::smallint AS bucket_id,
  array_agg(DISTINCT nid ORDER BY nid) AS read_ids,
  max(c.updated_at) AS updated_at
FROM public.notice_reads_compact c,
LATERAL unnest(c.read_ids) AS nid
WHERE trim(nid) <> ''
GROUP BY c.user_id, (hashtext(nid) & 63)::smallint
ON CONFLICT (user_id, bucket_id) DO UPDATE SET
  read_ids = (
    SELECT coalesce(array_agg(DISTINCT x ORDER BY x), '{}'::text[])
    FROM unnest(notice_reads_buckets.read_ids || EXCLUDED.read_ids) AS x
  ),
  updated_at = greatest(notice_reads_buckets.updated_at, EXCLUDED.updated_at);

-- Upgrade campusone_mark_notices_read to write to 64 hash buckets atomically
CREATE OR REPLACE FUNCTION public.campusone_mark_notices_read(p_notice_ids text[])
RETURNS integer
LANGUAGE plpgsql
SECURITY INVOKER
SET search_path = pg_catalog, public
AS $$
DECLARE
  v_uid uuid := auth.uid();
  v_now bigint := (extract(epoch from now()) * 1000)::bigint;
  v_inserted int := 0;
BEGIN
  IF v_uid IS NULL THEN
    RAISE EXCEPTION 'Authentication required' USING ERRCODE = '28000';
  END IF;

  WITH cleaned AS (
    SELECT DISTINCT trim(id) AS nid, (hashtext(trim(id)) & 63)::smallint AS b
    FROM unnest(coalesce(p_notice_ids, '{}'::text[])) AS id
    WHERE trim(id) <> ''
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
    INTO v_inserted
  FROM public.notice_reads_buckets
  WHERE user_id = v_uid;

  RETURN v_inserted;
END $$;

REVOKE ALL ON FUNCTION public.campusone_mark_notices_read(text[]) FROM public, anon;
GRANT EXECUTE ON FUNCTION public.campusone_mark_notices_read(text[]) TO authenticated;

-- Upgrade campusone_unmark_notice_read to remove from exact single bucket
CREATE OR REPLACE FUNCTION public.campusone_unmark_notice_read(p_notice_id text)
RETURNS integer
LANGUAGE plpgsql
SECURITY INVOKER
SET search_path = pg_catalog, public
AS $$
DECLARE
  v_uid uuid := auth.uid();
  v_clean text := trim(coalesce(p_notice_id, ''));
  v_bucket smallint;
  v_count int := 0;
BEGIN
  IF v_uid IS NULL THEN
    RAISE EXCEPTION 'Authentication required' USING ERRCODE = '28000';
  END IF;
  IF v_clean = '' THEN RETURN 0; END IF;
  v_bucket := (hashtext(v_clean) & 63)::smallint;

  UPDATE public.notice_reads_buckets
  SET read_ids = array_remove(read_ids, v_clean),
      updated_at = (extract(epoch from now()) * 1000)::bigint
  WHERE user_id = v_uid AND bucket_id = v_bucket;

  SELECT coalesce(sum(coalesce(array_length(read_ids, 1), 0)), 0)::int
    INTO v_count
  FROM public.notice_reads_buckets
  WHERE user_id = v_uid;

  RETURN v_count;
END $$;

REVOKE ALL ON FUNCTION public.campusone_unmark_notice_read(text) FROM public, anon;
GRANT EXECUTE ON FUNCTION public.campusone_unmark_notice_read(text) TO authenticated;

-- Delta-capable fetch RPC for Android (supports p_since_ms=0 for full restore on new device)
CREATE OR REPLACE FUNCTION public.campusone_get_read_notices(p_since_ms bigint DEFAULT 0)
RETURNS jsonb
LANGUAGE sql
STABLE
SECURITY INVOKER
SET search_path = pg_catalog, public
AS $$
  SELECT jsonb_build_object(
    'server_time', (extract(epoch from now()) * 1000)::bigint,
    'incremental', (coalesce(p_since_ms, 0) > 0),
    'buckets', coalesce((
      SELECT jsonb_agg(jsonb_build_object(
        'bucket_id', bucket_id,
        'read_ids', read_ids,
        'updated_at', updated_at
      ) ORDER BY bucket_id)
      FROM public.notice_reads_buckets
      WHERE user_id = auth.uid()
        AND (coalesce(p_since_ms, 0) <= 0 OR updated_at > p_since_ms)
    ), '[]'::jsonb)
  );
$$;

REVOKE ALL ON FUNCTION public.campusone_get_read_notices(bigint) FROM public, anon;
GRANT EXECUTE ON FUNCTION public.campusone_get_read_notices(bigint) TO authenticated;

-- ----------------------------------------------------------------------------
-- 3. Legacy-Client Compatibility Triggers (zero data loss during mixed rollout)
-- ----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION public.campusone_trg_mirror_attendance_log()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, public
AS $$
DECLARE
  v_uid uuid;
  v_slot_id text;
  v_state smallint;
BEGIN
  IF current_setting('campusone.skip_legacy_mirror', true) = '1' THEN
    RETURN coalesce(NEW, OLD);
  END IF;

  IF TG_OP = 'DELETE' THEN
    IF OLD.user_id !~ '^[0-9a-fA-F-]{36}$' THEN RETURN OLD; END IF;
    v_uid := OLD.user_id::uuid;
    v_slot_id := coalesce(nullif(replace(OLD.id, OLD.subject_id || '_' || OLD.date_iso || '_', ''), ''), 'default');
    PERFORM public.campusone_upsert_attendance_session_internal(
      v_uid, OLD.subject_id, 262::smallint, OLD.date_iso, v_slot_id, 0::smallint, ''
    );
    RETURN OLD;
  END IF;

  IF NEW.user_id !~ '^[0-9a-fA-F-]{36}$' THEN RETURN NEW; END IF;
  v_uid := NEW.user_id::uuid;
  v_slot_id := coalesce(nullif(replace(NEW.id, NEW.subject_id || '_' || NEW.date_iso || '_', ''), ''), 'default');
  v_state := CASE upper(coalesce(NEW.status, ''))
    WHEN 'ABSENT' THEN 1
    WHEN 'PRESENT' THEN 2
    WHEN 'CANCELLED' THEN 3
    WHEN 'CANCELED' THEN 3
    ELSE 0
  END;

  PERFORM public.campusone_upsert_attendance_session_internal(
    v_uid, NEW.subject_id, 262::smallint, NEW.date_iso, v_slot_id, v_state, coalesce(NEW.note, '')
  );
  RETURN NEW;
END $$;

DROP TRIGGER IF EXISTS trg_attendance_logs_mirror_to_binary ON public.attendance_logs;
CREATE TRIGGER trg_attendance_logs_mirror_to_binary
  AFTER INSERT OR UPDATE OR DELETE ON public.attendance_logs
  FOR EACH ROW
  EXECUTE FUNCTION public.campusone_trg_mirror_attendance_log();

CREATE OR REPLACE FUNCTION public.campusone_trg_mirror_notice_read()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, public
AS $$
DECLARE
  v_uid uuid;
  v_bucket smallint;
  v_now bigint := (extract(epoch from now()) * 1000)::bigint;
BEGIN
  IF current_setting('campusone.skip_legacy_mirror', true) = '1' THEN
    RETURN coalesce(NEW, OLD);
  END IF;

  IF TG_OP = 'DELETE' THEN
    IF OLD.user_id::text !~ '^[0-9a-fA-F-]{36}$' THEN RETURN OLD; END IF;
    v_uid := OLD.user_id::uuid;
    v_bucket := (hashtext(trim(OLD.notice_id::text)) & 63)::smallint;
    UPDATE public.notice_reads_buckets
    SET read_ids = array_remove(read_ids, trim(OLD.notice_id::text)),
        updated_at = v_now
    WHERE user_id = v_uid AND bucket_id = v_bucket;
    RETURN OLD;
  END IF;

  IF NEW.user_id::text !~ '^[0-9a-fA-F-]{36}$' THEN RETURN NEW; END IF;
  v_uid := NEW.user_id::uuid;
  v_bucket := (hashtext(trim(NEW.notice_id::text)) & 63)::smallint;
  INSERT INTO public.notice_reads_buckets (user_id, bucket_id, read_ids, updated_at)
  VALUES (v_uid, v_bucket, ARRAY[trim(NEW.notice_id::text)], v_now)
  ON CONFLICT (user_id, bucket_id) DO UPDATE SET
    read_ids = CASE WHEN trim(NEW.notice_id::text) = ANY(notice_reads_buckets.read_ids)
                    THEN notice_reads_buckets.read_ids
                    ELSE array_append(notice_reads_buckets.read_ids, trim(NEW.notice_id::text)) END,
    updated_at = EXCLUDED.updated_at;
  RETURN NEW;
END $$;

DROP TRIGGER IF EXISTS trg_notice_reads_mirror_to_buckets ON public.notice_reads;
CREATE TRIGGER trg_notice_reads_mirror_to_buckets
  AFTER INSERT OR DELETE ON public.notice_reads
  FOR EACH ROW
  EXECUTE FUNCTION public.campusone_trg_mirror_notice_read();
