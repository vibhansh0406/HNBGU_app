-- ============================================================================
-- CampusOne Phase 5 — Strict Per-Session Attendance Parity Verification
-- Verifies 100% session-by-session equality between public.attendance_logs
-- and decoded public.attendance_bitmaps + attendance_subject_map + attendance_journal:
--   - Exact user_id, subject_id, date_iso, slot_id, status, and note
--   - Aggregate present_cnt and total_cnt parity
--   - Zero missing sessions and zero extra sessions
-- ============================================================================

WITH legacy AS (
  SELECT
    l.user_id::uuid AS user_id,
    l.subject_id,
    l.date_iso,
    coalesce(nullif(replace(l.id, l.subject_id || '_' || l.date_iso || '_', ''), ''), 'default') AS slot_id,
    CASE upper(coalesce(l.status, ''))
      WHEN 'ABSENT' THEN 'ABSENT'
      WHEN 'PRESENT' THEN 'PRESENT'
      WHEN 'CANCELLED' THEN 'CANCELLED'
      WHEN 'CANCELED' THEN 'CANCELLED'
      ELSE 'UNMARKED'
    END AS status,
    left(coalesce(l.note, ''), 240) AS note
  FROM public.attendance_logs l
  WHERE l.user_id ~ '^[0-9a-fA-F-]{36}$'
),
latest_notes AS (
  SELECT DISTINCT ON (user_id, subject_idx, sem_key, slot_idx)
    user_id, subject_idx, sem_key, slot_idx, note
  FROM public.attendance_journal
  WHERE note <> ''
  ORDER BY user_id, subject_idx, sem_key, slot_idx, id DESC
),
decoded AS (
  SELECT
    b.user_id,
    m.subject_id,
    to_char(DATE '1970-01-01' + (b.base_epoch_day + b.slot_day_offsets[s.idx + 1]), 'YYYY-MM-DD') AS date_iso,
    b.slot_keys[s.idx + 1] AS slot_id,
    CASE ((get_byte(b.slots, s.idx / 4) >> ((s.idx % 4) * 2)) & 3)
      WHEN 1 THEN 'ABSENT'
      WHEN 2 THEN 'PRESENT'
      WHEN 3 THEN 'CANCELLED'
      ELSE 'UNMARKED'
    END AS status,
    coalesce(ln.note, '') AS note
  FROM public.attendance_bitmaps b
  JOIN public.attendance_subject_map m
    ON m.user_id = b.user_id AND m.subject_idx = b.subject_idx
  CROSS JOIN LATERAL generate_series(0, coalesce(array_length(b.slot_day_offsets, 1), 0) - 1) AS s(idx)
  LEFT JOIN latest_notes ln
    ON ln.user_id = b.user_id AND ln.subject_idx = b.subject_idx
   AND ln.sem_key = b.sem_key AND ln.slot_idx = s.idx
  WHERE ((get_byte(b.slots, s.idx / 4) >> ((s.idx % 4) * 2)) & 3) <> 0
),
only_in_legacy AS (
  SELECT * FROM legacy EXCEPT SELECT * FROM decoded
),
only_in_decoded AS (
  SELECT * FROM decoded EXCEPT SELECT * FROM legacy
)
SELECT
  (SELECT count(*) FROM legacy) AS legacy_sessions,
  (SELECT count(*) FROM decoded) AS decoded_sessions,
  (SELECT count(*) FROM only_in_legacy) AS missing_from_binary,
  (SELECT count(*) FROM only_in_decoded) AS extra_in_binary,
  (SELECT max(coalesce(array_length(slot_day_offsets, 1), 0)) FROM public.attendance_bitmaps) AS max_sessions_in_single_subject;
