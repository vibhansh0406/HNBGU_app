-- ============================================================================
-- CampusOne Phase 9 — Idempotent Historical Attendance Backfill & Reconcile
-- Uses the shared canonical helpers (campusone_is_uuid,
-- campusone_attendance_canonical_date, campusone_attendance_slot_key) and
-- reconciles through campusone_upsert_attendance_session_internal() so
-- existing slot_idx -> attendance_journal mappings are NEVER reordered or
-- orphaned on re-run, and stale slots absent from attendance_logs are cleared.
-- Idempotent & non-destructive: does NOT alter or delete public.attendance_logs.
-- ============================================================================

BEGIN;
SET LOCAL campusone.skip_legacy_mirror = '1';

-- 1. Reconcile every valid legacy attendance_logs row into attendance_bitmaps
--    (deduplicating any colliding canonical keys by latest updated_at, id).
DO $backfill$
DECLARE
  r record;
BEGIN
  -- Clear any currently decoded active bitmap slot (sem_key = 262) that no
  -- longer has a matching canonical marked row in attendance_logs.
  FOR r IN
    WITH legacy_keys AS (
      SELECT DISTINCT
        trim(l.user_id)::uuid AS user_id,
        l.subject_id,
        public.campusone_attendance_canonical_date(l.date_iso) AS date_iso,
        public.campusone_attendance_slot_key(l.id, l.subject_id, l.date_iso) AS slot_key
      FROM public.attendance_logs l
      WHERE public.campusone_is_uuid(l.user_id)
        AND public.campusone_attendance_canonical_date(l.date_iso) IS NOT NULL
        AND upper(trim(coalesce(l.status, ''))) IN ('ABSENT', 'PRESENT', 'CANCELLED', 'CANCELED')
    ),
    decoded_active AS (
      SELECT
        b.user_id,
        m.subject_id,
        b.sem_key,
        to_char(DATE '1970-01-01' + (b.base_epoch_day + b.slot_day_offsets[s.idx + 1]), 'YYYY-MM-DD') AS date_iso,
        b.slot_keys[s.idx + 1] AS slot_key
      FROM public.attendance_bitmaps b
      JOIN public.attendance_subject_map m
        ON m.user_id = b.user_id AND m.subject_idx = b.subject_idx
      CROSS JOIN LATERAL generate_series(0, coalesce(array_length(b.slot_day_offsets, 1), 0) - 1) AS s(idx)
      WHERE b.sem_key = 262
        AND ((get_byte(b.slots, s.idx / 4) >> ((s.idx % 4) * 2)) & 3) <> 0
    )
    SELECT d.user_id, d.subject_id, d.sem_key, d.date_iso, d.slot_key
    FROM decoded_active d
    LEFT JOIN legacy_keys k
      ON k.user_id = d.user_id
     AND k.subject_id = d.subject_id
     AND k.date_iso = d.date_iso
     AND k.slot_key = d.slot_key
    WHERE k.user_id IS NULL
  LOOP
    PERFORM public.campusone_upsert_attendance_session_internal(
      r.user_id, r.subject_id, r.sem_key, r.date_iso, r.slot_key, 0::smallint, ''
    );
  END LOOP;

  -- Upsert canonical marked sessions in deterministic date/id order.
  FOR r IN
    SELECT DISTINCT ON (user_id, subject_id, canon_date, slot_key)
      trim(l.user_id)::uuid AS user_id,
      l.subject_id,
      public.campusone_attendance_canonical_date(l.date_iso) AS canon_date,
      public.campusone_attendance_slot_key(l.id, l.subject_id, l.date_iso) AS slot_key,
      CASE upper(trim(coalesce(l.status, '')))
        WHEN 'ABSENT' THEN 1::smallint
        WHEN 'PRESENT' THEN 2::smallint
        WHEN 'CANCELLED' THEN 3::smallint
        WHEN 'CANCELED' THEN 3::smallint
      END AS state,
      left(coalesce(l.note, ''), 240) AS note
    FROM public.attendance_logs l
    WHERE public.campusone_is_uuid(l.user_id)
      AND public.campusone_attendance_canonical_date(l.date_iso) IS NOT NULL
      AND upper(trim(coalesce(l.status, ''))) IN ('ABSENT', 'PRESENT', 'CANCELLED', 'CANCELED')
    ORDER BY
      user_id,
      subject_id,
      canon_date ASC,
      slot_key ASC,
      coalesce(l.updated_at, 0) DESC,
      l.id DESC
  LOOP
    PERFORM public.campusone_upsert_attendance_session_internal(
      r.user_id, r.subject_id, 262::smallint, r.canon_date, r.slot_key, r.state, r.note
    );
  END LOOP;
END $backfill$;

COMMIT;
