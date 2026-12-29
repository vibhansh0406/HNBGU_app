-- ============================================================================
-- CampusOne Phase 5 — Safe Reconcile & Rollback Script
-- Reconstructs any newer writes from attendance_bitmaps back into attendance_logs
-- before optionally reverting Phase 5/3 objects. Preserves 100% of attendance data.
-- ============================================================================

BEGIN;
SET LOCAL campusone.skip_legacy_mirror = '1';

-- 1. Reconcile any bitmap sessions back into legacy attendance_logs (zero data loss)
WITH latest_notes AS (
  SELECT DISTINCT ON (user_id, subject_idx, sem_key, slot_idx)
    user_id, subject_idx, sem_key, slot_idx, note
  FROM public.attendance_journal
  ORDER BY user_id, subject_idx, sem_key, slot_idx, id DESC
),
decoded AS (
  SELECT
    b.user_id::text AS user_id,
    m.subject_id,
    to_char(DATE '1970-01-01' + (b.base_epoch_day + b.slot_day_offsets[s.idx + 1]), 'YYYY-MM-DD') AS date_iso,
    b.slot_keys[s.idx + 1] AS slot_id,
    CASE ((get_byte(b.slots, s.idx / 4) >> ((s.idx % 4) * 2)) & 3)
      WHEN 1 THEN 'ABSENT'
      WHEN 2 THEN 'PRESENT'
      WHEN 3 THEN 'CANCELLED'
      ELSE NULL
    END AS status,
    coalesce(ln.note, '') AS note,
    b.updated_at
  FROM public.attendance_bitmaps b
  JOIN public.attendance_subject_map m
    ON m.user_id = b.user_id AND m.subject_idx = b.subject_idx
  CROSS JOIN LATERAL generate_series(0, coalesce(array_length(b.slot_day_offsets, 1), 0) - 1) AS s(idx)
  LEFT JOIN latest_notes ln
    ON ln.user_id = b.user_id AND ln.subject_idx = b.subject_idx
   AND ln.sem_key = b.sem_key AND ln.slot_idx = s.idx
)
-- NOTE: Legacy rows whose id contains unnormalized trailing whitespace or
-- non-canonical date_iso will not collide on PRIMARY KEY (id) with the
-- canonical reconstructed id below; inspect duplicate_canonical_legacy_keys in
-- attendance_parity_check.sql before rolling back if any exist.
INSERT INTO public.attendance_logs (id, user_id, subject_id, date_iso, status, note, updated_at)
SELECT
  CASE WHEN slot_id LIKE 'att-%' THEN slot_id ELSE subject_id || '_' || date_iso || '_' || slot_id END,
  user_id,
  subject_id,
  date_iso,
  status,
  note,
  updated_at
FROM decoded
WHERE status IS NOT NULL
ON CONFLICT (id) DO UPDATE SET
  status = EXCLUDED.status,
  note = EXCLUDED.note,
  updated_at = EXCLUDED.updated_at;

COMMIT;

-- 2. Optional full teardown of binary engine (uncomment only if abandoning binary engine):
-- DROP TRIGGER IF EXISTS trg_attendance_logs_mirror_to_binary ON public.attendance_logs;
-- DROP FUNCTION IF EXISTS public.campusone_trg_mirror_attendance_log();
-- DROP FUNCTION IF EXISTS public.campusone_get_attendance_snapshot();
-- DROP FUNCTION IF EXISTS public.campusone_set_attendance_batch(jsonb);
-- DROP FUNCTION IF EXISTS public.campusone_set_attendance_session(text, smallint, text, text, smallint, text);
-- DROP FUNCTION IF EXISTS public.campusone_upsert_attendance_session_internal(uuid, text, smallint, text, text, smallint, text);
-- DROP FUNCTION IF EXISTS public.campusone_set_attendance_slot(smallint, smallint, smallint, smallint, text);
-- DROP TABLE IF EXISTS public.attendance_journal;
-- DROP TABLE IF EXISTS public.attendance_bitmaps;
-- DROP TABLE IF EXISTS public.attendance_subject_map;
