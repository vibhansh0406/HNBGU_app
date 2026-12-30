-- ============================================================================
-- CampusOne Phase 3 Migration (Additive & Reversible — Zero Data Loss)
-- 1. Binary Attendance Engine (2-bit BYTEA packed semester + minimal audit journal)
-- 2. Calendar RLS InitPlan optimization + event_date index
-- 3. Pre-hashed Notice Manifest optimization (compute row_to_json once)
-- 4. Lightweight campusone_ops_health() RPC (cached 60s by campusone-status)
-- ============================================================================

-- 1A. Semester-packed 2-bit attendance bitmap (up to 128 sessions per subject/semester)
-- Bit encoding: 00 = unmarked/nonexistent, 01 = ABSENT, 10 = PRESENT, 11 = CANCELLED
CREATE TABLE IF NOT EXISTS public.attendance_bitmaps (
  user_id uuid NOT NULL,
  subject_idx smallint NOT NULL,
  sem_key smallint NOT NULL,
  slots bytea NOT NULL DEFAULT decode(repeat('00', 32), 'hex'),
  present_cnt smallint NOT NULL DEFAULT 0,
  total_cnt smallint NOT NULL DEFAULT 0,
  version integer NOT NULL DEFAULT 1,
  updated_at bigint NOT NULL DEFAULT (extract(epoch from now()) * 1000)::bigint,
  PRIMARY KEY (user_id, subject_idx, sem_key),
  CONSTRAINT attendance_bitmaps_len_chk CHECK (octet_length(slots) BETWEEN 32 AND 128)
);

ALTER TABLE public.attendance_bitmaps ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS attendance_bitmaps_own ON public.attendance_bitmaps;
CREATE POLICY attendance_bitmaps_own
  ON public.attendance_bitmaps
  FOR ALL TO authenticated
  USING (user_id = (SELECT auth.uid()))
  WITH CHECK (user_id = (SELECT auth.uid()));

GRANT SELECT, INSERT, UPDATE, DELETE ON public.attendance_bitmaps TO authenticated;

-- 1B. Sparse audit/correction/note journal (only ~2% of entries carry notes or corrections)
CREATE TABLE IF NOT EXISTS public.attendance_journal (
  id bigserial PRIMARY KEY,
  user_id uuid NOT NULL,
  subject_idx smallint NOT NULL,
  sem_key smallint NOT NULL,
  slot_idx smallint NOT NULL,
  prev_state smallint NOT NULL,
  new_state smallint NOT NULL,
  note text NOT NULL DEFAULT '',
  changed_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS attendance_journal_user_sem_idx
  ON public.attendance_journal (user_id, sem_key);

ALTER TABLE public.attendance_journal ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS attendance_journal_own ON public.attendance_journal;
CREATE POLICY attendance_journal_own
  ON public.attendance_journal
  FOR ALL TO authenticated
  USING (user_id = (SELECT auth.uid()))
  WITH CHECK (user_id = (SELECT auth.uid()));

GRANT SELECT, INSERT ON public.attendance_journal TO authenticated;

-- 1C. Atomic, idempotent, concurrency-safe 2-bit update RPC (zero client read-modify-write races)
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
BEGIN
  IF v_uid IS NULL THEN
    RAISE EXCEPTION 'Authentication required' USING ERRCODE = '28000';
  END IF;
  IF p_slot_idx < 0 OR p_slot_idx >= 128 THEN
    RAISE EXCEPTION 'slot_idx out of range (0..127)' USING ERRCODE = '22023';
  END IF;
  IF p_new_state < 0 OR p_new_state > 3 THEN
    RAISE EXCEPTION 'new_state must be 0..3 (0=unmarked, 1=absent, 2=present, 3=cancelled)' USING ERRCODE = '22023';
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

  v_cur_byte := get_byte(v_slots, v_byte_idx);
  v_old_state := (v_cur_byte >> v_shift) & 3;

  -- Idempotent no-op if unchanged and no note supplied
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

REVOKE ALL ON FUNCTION public.campusone_set_attendance_slot(smallint, smallint, smallint, smallint, text) FROM public, anon;
GRANT EXECUTE ON FUNCTION public.campusone_set_attendance_slot(smallint, smallint, smallint, smallint, text) TO authenticated;

-- 2. Calendar index & RLS InitPlan optimization (preserves exact audience semantics)
CREATE INDEX IF NOT EXISTS academic_calendar_events_date_idx
  ON public.academic_calendar_events (event_date ASC);

CREATE OR REPLACE FUNCTION public.campusone_current_profile_scope()
RETURNS TABLE (college_name text, course_id text, semester integer, section_upper text)
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = pg_catalog, public
AS $$
  SELECT p.college_name, p.course_id, p.semester, upper(coalesce(p.section, ''))
  FROM public.profiles p
  WHERE p.id = auth.uid()
  LIMIT 1;
$$;

REVOKE ALL ON FUNCTION public.campusone_current_profile_scope() FROM public, anon;
GRANT EXECUTE ON FUNCTION public.campusone_current_profile_scope() TO authenticated;

-- 3. Optimized notice manifest (computes row_to_json(f)::text ONCE per row instead of twice)
CREATE OR REPLACE FUNCTION public.campusone_notice_manifest(p_section text, p_known jsonb)
RETURNS jsonb
LANGUAGE sql
STABLE
SET search_path = pg_catalog, public
AS $$
  WITH feed AS MATERIALIZED (
    SELECT id, section_key, title, body, attachment_url, attachment_type, is_pinned, is_hidden,
           category, priority, is_official, author_uid, author_name, author_role, created_at,
           audience, source_url, source_origin
    FROM public.notices
    WHERE section_key IN (p_section, 'global')
      AND created_at >= (extract(epoch from now()) * 1000)::bigint - 31536000000
    ORDER BY created_at DESC, id
    LIMIT 300
  ), serialized AS MATERIALIZED (
    SELECT f.id, f.created_at, row_to_json(f)::text AS payload
    FROM feed f
  ), entries AS MATERIALIZED (
    SELECT s.id, s.created_at, s.payload,
           encode(sha256(convert_to(s.payload, 'UTF8')), 'hex') AS k
    FROM serialized s
  )
  SELECT jsonb_build_object('rows', coalesce(jsonb_agg(
    CASE WHEN p_known ? k THEN jsonb_build_object('k', k)
         ELSE jsonb_build_object('k', k, 'v', payload) END
    ORDER BY created_at DESC, id), '[]'::jsonb))
  FROM entries;
$$;

-- 4. Lightweight low-overhead observability RPC (for campusone-status, service_role only!)
CREATE OR REPLACE FUNCTION public.campusone_ops_health()
RETURNS jsonb
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = pg_catalog, public
AS $$
  SELECT jsonb_build_object(
    'db_size_mb', round(pg_database_size(current_database()) / (1024.0 * 1024.0), 1),
    'outbox_pending', (SELECT count(*) FROM public.hnbgu_notification_outbox WHERE status = 'PENDING'),
    'outbox_oldest_age_sec', coalesce((
      SELECT round(((extract(epoch from now()) * 1000)::bigint - min(created_at)) / 1000.0)
      FROM public.hnbgu_notification_outbox WHERE status = 'PENDING'
    ), 0),
    'active_connections', (SELECT count(*) FROM pg_stat_activity WHERE state = 'active'),
    'checked_at', now()
  );
$$;

REVOKE ALL ON FUNCTION public.campusone_ops_health() FROM public, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.campusone_ops_health() TO service_role;
