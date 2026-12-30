-- ============================================================================
-- CampusOne Phase 9 Task 2 — Attendance Parity Normalization
--
-- Fixes concrete slot-key, date-format, UUID-validation, trigger UPDATE-key,
-- and note-clearing defects that cause missing/extra mismatches between
-- public.attendance_logs and public.attendance_bitmaps / attendance_journal:
--   1. replace(id, prefix, '') stripped all occurrences instead of only the
--      leading prefix and skipped trim(), diverging from
--      campusone_upsert_attendance_session_internal()'s trim(p_slot_id).
--   2. Non-canonical date_iso strings (e.g. '2026-9-1', ' 2026-09-01 ',
--      '2026-09-01T10:00:00Z') were cast to DATE on write but compared raw on
--      parity check.
--   3. Loose UUID regex '^[0-9a-fA-F-]{36}$' accepted non-UUID strings and did
--      not trim().
--   4. UPDATE trigger on attendance_logs did not clear OLD slot when id,
--      user_id, subject_id, or date_iso changed, leaving orphaned slots.
--   5. latest_notes filtered WHERE note <> '', resurrecting stale notes when
--      a session note was later cleared to ''.
--
-- Transaction-compatible (no BEGIN/COMMIT), idempotent, non-destructive.
-- ============================================================================

-- Strict canonical UUID check (rejects malformed 36-char strings).
CREATE OR REPLACE FUNCTION public.campusone_is_uuid(p_text text)
RETURNS boolean
LANGUAGE sql
IMMUTABLE
SET search_path = ''
AS $fn$
  SELECT coalesce(trim(p_text), '') ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$';
$fn$;

REVOKE ALL ON FUNCTION public.campusone_is_uuid(text) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.campusone_is_uuid(text) TO service_role;

-- Canonical YYYY-MM-DD normalization for attendance date_iso values.
CREATE OR REPLACE FUNCTION public.campusone_attendance_canonical_date(p_date_iso text)
RETURNS text
LANGUAGE plpgsql
IMMUTABLE
SET search_path = ''
AS $fn$
DECLARE
  v_trim text := trim(coalesce(p_date_iso, ''));
BEGIN
  IF v_trim = '' THEN
    RETURN NULL;
  END IF;
  RETURN to_char(v_trim::date, 'YYYY-MM-DD');
EXCEPTION WHEN invalid_datetime_format OR datetime_field_overflow THEN
  RETURN NULL;
END $fn$;

REVOKE ALL ON FUNCTION public.campusone_attendance_canonical_date(text) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.campusone_attendance_canonical_date(text) TO service_role;

-- Single canonical slot-key extractor shared by trigger, backfill, and parity check.
-- Strips ONLY a leading "<subject_id>_<date_iso>_" (raw or canonical YYYY-MM-DD),
-- trims whitespace, and defaults blank results to 'default'.
CREATE OR REPLACE FUNCTION public.campusone_attendance_slot_key(
  p_id text,
  p_subject_id text,
  p_date_iso text
) RETURNS text
LANGUAGE sql
IMMUTABLE
SET search_path = ''
AS $fn$
  SELECT coalesce(
    nullif(
      trim(
        CASE
          WHEN p_id IS NULL THEN ''
          WHEN p_subject_id IS NOT NULL AND p_date_iso IS NOT NULL
               AND left(p_id, length(p_subject_id || '_' || p_date_iso || '_'))
                   = (p_subject_id || '_' || p_date_iso || '_')
            THEN substr(p_id, length(p_subject_id || '_' || p_date_iso || '_') + 1)
          WHEN p_subject_id IS NOT NULL AND p_date_iso IS NOT NULL
               AND public.campusone_attendance_canonical_date(p_date_iso) IS NOT NULL
               AND left(p_id, length(p_subject_id || '_' || public.campusone_attendance_canonical_date(p_date_iso) || '_'))
                   = (p_subject_id || '_' || public.campusone_attendance_canonical_date(p_date_iso) || '_')
            THEN substr(p_id, length(p_subject_id || '_' || public.campusone_attendance_canonical_date(p_date_iso) || '_') + 1)
          ELSE p_id
        END
      ),
      ''
    ),
    'default'
  );
$fn$;

REVOKE ALL ON FUNCTION public.campusone_attendance_slot_key(text, text, text) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.campusone_attendance_slot_key(text, text, text) TO service_role;

-- Update legacy-client compatibility trigger to use canonical helpers and
-- clear OLD slot if an UPDATE changes (user_id, subject_id, date_iso, id).
CREATE OR REPLACE FUNCTION public.campusone_trg_mirror_attendance_log()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $fn$
DECLARE
  v_old_uid uuid;
  v_old_date text;
  v_old_slot text;
  v_new_uid uuid;
  v_new_date text;
  v_new_slot text;
  v_state smallint;
BEGIN
  IF current_setting('campusone.skip_legacy_mirror', true) = '1' THEN
    RETURN coalesce(NEW, OLD);
  END IF;

  IF TG_OP = 'DELETE' THEN
    IF NOT public.campusone_is_uuid(OLD.user_id) THEN RETURN OLD; END IF;
    v_old_date := public.campusone_attendance_canonical_date(OLD.date_iso);
    IF v_old_date IS NULL THEN RETURN OLD; END IF;
    v_old_uid := trim(OLD.user_id)::uuid;
    v_old_slot := public.campusone_attendance_slot_key(OLD.id, OLD.subject_id, OLD.date_iso);
    PERFORM public.campusone_upsert_attendance_session_internal(
      v_old_uid, OLD.subject_id, 262::smallint, v_old_date, v_old_slot, 0::smallint, ''
    );
    RETURN OLD;
  END IF;

  IF TG_OP = 'UPDATE' AND public.campusone_is_uuid(OLD.user_id) THEN
    v_old_date := public.campusone_attendance_canonical_date(OLD.date_iso);
    v_new_date := public.campusone_attendance_canonical_date(NEW.date_iso);
    v_old_slot := public.campusone_attendance_slot_key(OLD.id, OLD.subject_id, OLD.date_iso);
    v_new_slot := public.campusone_attendance_slot_key(NEW.id, NEW.subject_id, NEW.date_iso);
    IF v_old_date IS NOT NULL AND (
      trim(OLD.user_id) IS DISTINCT FROM trim(NEW.user_id)
      OR OLD.subject_id IS DISTINCT FROM NEW.subject_id
      OR v_old_date IS DISTINCT FROM v_new_date
      OR v_old_slot IS DISTINCT FROM v_new_slot
    ) THEN
      v_old_uid := trim(OLD.user_id)::uuid;
      PERFORM public.campusone_upsert_attendance_session_internal(
        v_old_uid, OLD.subject_id, 262::smallint, v_old_date, v_old_slot, 0::smallint, ''
      );
    END IF;
  END IF;

  IF NOT public.campusone_is_uuid(NEW.user_id) THEN RETURN NEW; END IF;
  v_new_date := public.campusone_attendance_canonical_date(NEW.date_iso);
  IF v_new_date IS NULL THEN RETURN NEW; END IF;
  v_new_uid := trim(NEW.user_id)::uuid;
  v_new_slot := public.campusone_attendance_slot_key(NEW.id, NEW.subject_id, NEW.date_iso);
  v_state := CASE upper(trim(coalesce(NEW.status, '')))
    WHEN 'ABSENT' THEN 1
    WHEN 'PRESENT' THEN 2
    WHEN 'CANCELLED' THEN 3
    WHEN 'CANCELED' THEN 3
    ELSE 0
  END;

  PERFORM public.campusone_upsert_attendance_session_internal(
    v_new_uid, NEW.subject_id, 262::smallint, v_new_date, v_new_slot, v_state, coalesce(NEW.note, '')
  );
  RETURN NEW;
END $fn$;

REVOKE ALL ON FUNCTION public.campusone_trg_mirror_attendance_log() FROM PUBLIC, anon, authenticated;

-- Fix latest_notes in compact snapshot RPC so a cleared note ('') supersedes
-- an older non-empty journal note instead of resurrecting stale text.
CREATE OR REPLACE FUNCTION public.campusone_get_attendance_snapshot()
RETURNS jsonb
LANGUAGE sql
STABLE
SECURITY INVOKER
SET search_path = pg_catalog, public
AS $fn$
  WITH latest_notes AS (
    SELECT DISTINCT ON (subject_idx, sem_key, slot_idx)
      subject_idx, sem_key, slot_idx, note
    FROM public.attendance_journal
    WHERE user_id = (SELECT auth.uid())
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
      WHERE ln.subject_idx = b.subject_idx
        AND ln.sem_key = b.sem_key
        AND ln.note <> ''
    ), '{}'::jsonb)
  ) ORDER BY b.sem_key, b.subject_idx), '[]'::jsonb)
  FROM public.attendance_bitmaps b
  JOIN public.attendance_subject_map m
    ON m.user_id = b.user_id AND m.subject_idx = b.subject_idx
  WHERE b.user_id = (SELECT auth.uid());
$fn$;

REVOKE ALL ON FUNCTION public.campusone_get_attendance_snapshot() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.campusone_get_attendance_snapshot() TO authenticated;

-- Also update campusone_upsert_attendance_session_internal so identical re-upsert
-- with trimmed blank note matches the normalized note behavior consistently.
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
SET search_path = ''
AS $fn$
DECLARE
  v_subject_idx smallint;
  v_slots bytea;
  v_offsets smallint[];
  v_keys text[];
  v_base_day int;
  v_canon_date text;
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
  v_clean_note text := left(coalesce(p_note, ''), 240);
  v_last_note text := '';
BEGIN
  IF p_new_state < 0 OR p_new_state > 3 THEN
    RAISE EXCEPTION 'new_state must be 0..3' USING ERRCODE = '22023';
  END IF;

  v_canon_date := public.campusone_attendance_canonical_date(p_date_iso);
  IF v_canon_date IS NULL THEN
    RAISE EXCEPTION 'invalid date_iso: %', coalesce(p_date_iso, '<null>') USING ERRCODE = '22007';
  END IF;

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

  v_epoch_day := (v_canon_date::date - DATE '1970-01-01');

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

  FOR v_i IN 1..coalesce(array_length(v_offsets, 1), 0) LOOP
    IF v_offsets[v_i] = v_day_offset AND v_keys[v_i] = v_clean_slot THEN
      v_slot_idx := v_i - 1;
      EXIT;
    END IF;
  END LOOP;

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

  -- Check latest journal note so re-upserts neither duplicate notes nor skip explicit note clears.
  IF v_old_state = p_new_state THEN
    SELECT coalesce(note, '') INTO v_last_note
    FROM public.attendance_journal
    WHERE user_id = p_uid AND subject_idx = v_subject_idx AND sem_key = p_sem_key AND slot_idx = v_slot_idx::smallint
    ORDER BY id DESC LIMIT 1;
    IF NOT FOUND THEN
      v_last_note := '';
    END IF;
    IF v_last_note = v_clean_note THEN
      RETURN jsonb_build_object(
        'subject_idx', v_subject_idx, 'slot_idx', v_slot_idx,
        'version', v_ver, 'present_cnt', v_present, 'total_cnt', v_total, 'changed', false
      );
    END IF;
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

  IF v_old_state <> p_new_state OR v_last_note IS DISTINCT FROM v_clean_note THEN
    IF v_old_state <> 0 OR v_clean_note <> '' THEN
      INSERT INTO public.attendance_journal (user_id, subject_idx, sem_key, slot_idx, prev_state, new_state, note)
      VALUES (p_uid, v_subject_idx, p_sem_key, v_slot_idx::smallint, v_old_state::smallint, p_new_state, v_clean_note);
    END IF;
  END IF;

  RETURN jsonb_build_object(
    'subject_idx', v_subject_idx, 'slot_idx', v_slot_idx,
    'version', v_ver + 1, 'present_cnt', v_present, 'total_cnt', v_total, 'changed', true
  );
END $fn$;

REVOKE ALL ON FUNCTION public.campusone_upsert_attendance_session_internal(uuid, text, smallint, text, text, smallint, text) FROM PUBLIC, anon, authenticated;
