-- Regression test for Phase 9 Task 2: Attendance parity & normalization
-- Covers: trailing whitespace slot_id, whitespace-only slot_id, repeated prefix
-- in id, non-canonical date_iso, att- legacy IDs, note clearing, UPDATE key
-- change, DELETE mirror, malformed 36-char UUID, UNMARKED row, duplicate
-- canonical keys, and idempotent helper privileges.
BEGIN;

DO $$
BEGIN
  IF has_function_privilege('anon', 'public.campusone_attendance_slot_key(text,text,text)', 'EXECUTE')
     OR has_function_privilege('authenticated', 'public.campusone_attendance_slot_key(text,text,text)', 'EXECUTE') THEN
    RAISE EXCEPTION 'campusone_attendance_slot_key must be service_role/owner only';
  END IF;
  IF has_function_privilege('anon', 'public.campusone_attendance_canonical_date(text)', 'EXECUTE')
     OR has_function_privilege('authenticated', 'public.campusone_attendance_canonical_date(text)', 'EXECUTE') THEN
    RAISE EXCEPTION 'campusone_attendance_canonical_date must be service_role/owner only';
  END IF;
  IF has_function_privilege('anon', 'public.campusone_is_uuid(text)', 'EXECUTE')
     OR has_function_privilege('authenticated', 'public.campusone_is_uuid(text)', 'EXECUTE') THEN
    RAISE EXCEPTION 'campusone_is_uuid must be service_role/owner only';
  END IF;

  -- Unit assertions on normalization helpers
  IF public.campusone_attendance_slot_key('cs101_2026-09-01_s1 ', 'cs101', '2026-09-01') IS DISTINCT FROM 's1' THEN
    RAISE EXCEPTION 'Failed to trim slot suffix';
  END IF;
  IF public.campusone_attendance_slot_key('cs101_2026-09-01_   ', 'cs101', '2026-09-01') IS DISTINCT FROM 'default' THEN
    RAISE EXCEPTION 'Failed to default whitespace-only slot suffix';
  END IF;
  IF public.campusone_attendance_slot_key('cs101_2026-09-01_cs101_2026-09-01_lab', 'cs101', '2026-09-01') IS DISTINCT FROM 'cs101_2026-09-01_lab' THEN
    RAISE EXCEPTION 'Stripped repeated substring instead of leading prefix';
  END IF;
  IF public.campusone_attendance_slot_key('cs101_2026-09-01_p2', 'cs101', '2026-09-01T10:30:00Z') IS DISTINCT FROM 'p2' THEN
    RAISE EXCEPTION 'Failed canonical date prefix strip';
  END IF;
  IF public.campusone_attendance_canonical_date(' 2026-9-1 ') IS DISTINCT FROM '2026-09-01' THEN
    RAISE EXCEPTION 'Failed canonical date normalization';
  END IF;
  IF public.campusone_attendance_canonical_date('not-a-date') IS NOT NULL THEN
    RAISE EXCEPTION 'Invalid date should return NULL';
  END IF;
  IF public.campusone_is_uuid('------------------------------------') THEN
    RAISE EXCEPTION 'Malformed 36-char string accepted as UUID';
  END IF;
  IF NOT public.campusone_is_uuid('  e9000000-0000-4000-8000-000000000001  ') THEN
    RAISE EXCEPTION 'Valid padded UUID rejected';
  END IF;
END $$;

INSERT INTO auth.users(id, email)
VALUES ('e9000000-0000-4000-8000-000000000001', 'p9-att@example.invalid')
ON CONFLICT (id) DO NOTHING;

INSERT INTO public.profiles(id, email, role, is_suspended)
VALUES ('e9000000-0000-4000-8000-000000000001', 'p9-att@example.invalid', 'STUDENT', false)
ON CONFLICT (id) DO NOTHING;

-- Exercise trigger mirror with every normalization edge case
INSERT INTO public.attendance_logs (id, user_id, subject_id, date_iso, status, note, updated_at) VALUES
  ('cs101_2026-09-01_s1 ', 'e9000000-0000-4000-8000-000000000001', 'cs101', '2026-09-01', 'PRESENT', 'trailing space', 1000),
  ('cs101_2026-09-02_   ', 'e9000000-0000-4000-8000-000000000001', 'cs101', '2026-09-02', 'ABSENT', 'blank slot', 1001),
  ('cs101_2026-09-03_cs101_2026-09-03_lab', 'e9000000-0000-4000-8000-000000000001', 'cs101', '2026-09-03', 'PRESENT', 'repeated prefix', 1002),
  ('cs101_2026-9-4_p1', 'e9000000-0000-4000-8000-000000000001', 'cs101', '2026-9-4', 'PRESENT', 'non-padded date', 1003),
  ('cs101_2026-09-05_p2', 'e9000000-0000-4000-8000-000000000001', 'cs101', '2026-09-05T10:30:00Z', 'CANCELLED', 'timestamp date', 1004),
  ('att-1760000001', 'e9000000-0000-4000-8000-000000000001', 'cs101', '2026-09-06', 'PRESENT', 'legacy att id', 1005),
  ('cs101_2026-09-07_clear', 'e9000000-0000-4000-8000-000000000001', 'cs101', '2026-09-07', 'PRESENT', 'initial note', 1006),
  ('cs101_2026-09-08_old', 'e9000000-0000-4000-8000-000000000001', 'cs101', '2026-09-08', 'PRESENT', 'move me', 1007),
  ('cs101_2026-09-09_del', 'e9000000-0000-4000-8000-000000000001', 'cs101', '2026-09-09', 'ABSENT', 'delete me', 1008),
  ('cs101_2026-09-10_unm', 'e9000000-0000-4000-8000-000000000001', 'cs101', '2026-09-10', 'UNMARKED', '', 1009),
  ('bad_uuid_row', '------------------------------------', 'cs101', '2026-09-11', 'PRESENT', '', 1010);

-- Clear note on cs101_2026-09-07_clear
UPDATE public.attendance_logs SET note = '', updated_at = 1020
 WHERE id = 'cs101_2026-09-07_clear';

-- Move key on cs101_2026-09-08_old -> new date/slot
UPDATE public.attendance_logs SET date_iso = '2026-09-12', id = 'cs101_2026-09-12_moved', updated_at = 1021
 WHERE id = 'cs101_2026-09-08_old';

-- Delete cs101_2026-09-09_del
DELETE FROM public.attendance_logs WHERE id = 'cs101_2026-09-09_del';

-- Verify zero missing and zero extra across the parity query
DO $$
DECLARE
  v_missing bigint;
  v_extra bigint;
  v_bad_uuid bigint;
  v_unmarked bigint;
  v_snap jsonb;
  v_notes jsonb;
BEGIN
  WITH raw_legacy AS (
    SELECT
      l.id, l.user_id AS raw_user_id, l.subject_id,
      public.campusone_is_uuid(l.user_id) AS valid_uuid,
      public.campusone_attendance_canonical_date(l.date_iso) AS date_iso,
      public.campusone_attendance_slot_key(l.id, l.subject_id, l.date_iso) AS slot_id,
      CASE upper(trim(coalesce(l.status, '')))
        WHEN 'ABSENT' THEN 'ABSENT'
        WHEN 'PRESENT' THEN 'PRESENT'
        WHEN 'CANCELLED' THEN 'CANCELLED'
        WHEN 'CANCELED' THEN 'CANCELLED'
        ELSE 'UNMARKED'
      END AS status,
      left(coalesce(l.note, ''), 240) AS note,
      coalesce(l.updated_at, 0) AS updated_at
    FROM public.attendance_logs l
    WHERE l.user_id = 'e9000000-0000-4000-8000-000000000001' OR l.id = 'bad_uuid_row'
  ),
  legacy_valid AS (
    SELECT DISTINCT ON (trim(raw_user_id)::uuid, subject_id, date_iso, slot_id)
      trim(raw_user_id)::uuid AS user_id, subject_id, date_iso, slot_id, status, note
    FROM raw_legacy
    WHERE valid_uuid AND date_iso IS NOT NULL AND status <> 'UNMARKED'
    ORDER BY trim(raw_user_id)::uuid, subject_id, date_iso, slot_id, updated_at DESC, id DESC
  ),
  latest_notes AS (
    SELECT DISTINCT ON (user_id, subject_idx, sem_key, slot_idx)
      user_id, subject_idx, sem_key, slot_idx, note
    FROM public.attendance_journal
    WHERE user_id = 'e9000000-0000-4000-8000-000000000001'::uuid
    ORDER BY user_id, subject_idx, sem_key, slot_idx, id DESC
  ),
  decoded AS (
    SELECT
      b.user_id, m.subject_id,
      to_char(DATE '1970-01-01' + (b.base_epoch_day + b.slot_day_offsets[s.idx + 1]), 'YYYY-MM-DD') AS date_iso,
      b.slot_keys[s.idx + 1] AS slot_id,
      CASE ((get_byte(b.slots, s.idx / 4) >> ((s.idx % 4) * 2)) & 3)
        WHEN 1 THEN 'ABSENT' WHEN 2 THEN 'PRESENT' WHEN 3 THEN 'CANCELLED' ELSE 'UNMARKED'
      END AS status,
      coalesce(ln.note, '') AS note
    FROM public.attendance_bitmaps b
    JOIN public.attendance_subject_map m
      ON m.user_id = b.user_id AND m.subject_idx = b.subject_idx
    CROSS JOIN LATERAL generate_series(0, coalesce(array_length(b.slot_day_offsets, 1), 0) - 1) AS s(idx)
    LEFT JOIN latest_notes ln
      ON ln.user_id = b.user_id AND ln.subject_idx = b.subject_idx
     AND ln.sem_key = b.sem_key AND ln.slot_idx = s.idx
    WHERE b.user_id = 'e9000000-0000-4000-8000-000000000001'::uuid
      AND ((get_byte(b.slots, s.idx / 4) >> ((s.idx % 4) * 2)) & 3) <> 0
  )
  SELECT
    (SELECT count(*) FROM (SELECT * FROM legacy_valid EXCEPT SELECT * FROM decoded) m),
    (SELECT count(*) FROM (SELECT * FROM decoded EXCEPT SELECT * FROM legacy_valid) e),
    (SELECT count(*) FROM raw_legacy WHERE NOT valid_uuid),
    (SELECT count(*) FROM raw_legacy WHERE valid_uuid AND date_iso IS NOT NULL AND status = 'UNMARKED')
  INTO v_missing, v_extra, v_bad_uuid, v_unmarked;

  IF v_missing <> 0 OR v_extra <> 0 THEN
    RAISE EXCEPTION 'Attendance parity mismatch: missing=%, extra=%', v_missing, v_extra;
  END IF;
  IF v_bad_uuid <> 1 OR v_unmarked <> 1 THEN
    RAISE EXCEPTION 'Unexpected diagnostic counts: bad_uuid=%, unmarked=%', v_bad_uuid, v_unmarked;
  END IF;

  -- Verify snapshot RPC omits the cleared note ('initial note' must not resurrect)
  PERFORM set_config('request.jwt.claim.sub', 'e9000000-0000-4000-8000-000000000001', true);
  PERFORM set_config('request.jwt.claim.role', 'authenticated', true);
  PERFORM set_config('request.jwt.claims', '{"sub":"e9000000-0000-4000-8000-000000000001","role":"authenticated"}', true);
  SET LOCAL ROLE authenticated;
  SELECT public.campusone_get_attendance_snapshot() INTO v_snap;
  RESET ROLE;
  v_notes := coalesce(v_snap->0->'notes', '{}'::jsonb);
  IF v_notes::text LIKE '%initial note%' THEN
    RAISE EXCEPTION 'Cleared note resurrected in campusone_get_attendance_snapshot(): %', v_notes;
  END IF;
  RAISE NOTICE 'phase9_attendance_parity passed: missing=0, extra=0, bad_uuid=1, unmarked=1';
END $$;

ROLLBACK;
