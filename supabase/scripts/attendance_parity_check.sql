-- ============================================================================
-- CampusOne Phase 9 — Strict Per-Session Attendance Parity Verification
-- Verifies 100% session-by-session equality between public.attendance_logs
-- and decoded public.attendance_bitmaps + attendance_subject_map + attendance_journal
-- using shared canonical UUID, date, slot-key, and latest-note semantics.
-- Surfaces diagnostics (unmarked_legacy_rows, invalid_uuid_rows,
-- invalid_date_rows, duplicate_canonical_legacy_keys) alongside parity counts.
-- ============================================================================

WITH raw_legacy AS (
  SELECT
    l.id,
    l.user_id AS raw_user_id,
    l.subject_id,
    l.date_iso AS raw_date_iso,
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
),
legacy_valid AS (
  SELECT DISTINCT ON (trim(raw_user_id)::uuid, subject_id, date_iso, slot_id)
    trim(raw_user_id)::uuid AS user_id,
    subject_id,
    date_iso,
    slot_id,
    status,
    note
  FROM raw_legacy
  WHERE valid_uuid
    AND date_iso IS NOT NULL
    AND status <> 'UNMARKED'
  ORDER BY trim(raw_user_id)::uuid, subject_id, date_iso, slot_id, updated_at DESC, id DESC
),
dup_keys AS (
  SELECT count(*) AS cnt
  FROM (
    SELECT trim(raw_user_id)::uuid, subject_id, date_iso, slot_id
    FROM raw_legacy
    WHERE valid_uuid AND date_iso IS NOT NULL AND status <> 'UNMARKED'
    GROUP BY 1, 2, 3, 4
    HAVING count(*) > 1
  ) d
),
latest_notes AS (
  SELECT DISTINCT ON (user_id, subject_idx, sem_key, slot_idx)
    user_id, subject_idx, sem_key, slot_idx, note
  FROM public.attendance_journal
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
  SELECT * FROM legacy_valid EXCEPT ALL SELECT * FROM decoded
),
only_in_decoded AS (
  SELECT * FROM decoded EXCEPT ALL SELECT * FROM legacy_valid
)
SELECT
  (SELECT count(*) FROM legacy_valid) AS legacy_sessions,
  (SELECT count(*) FROM decoded) AS decoded_sessions,
  (SELECT count(*) FROM only_in_legacy) AS missing_from_binary,
  (SELECT count(*) FROM only_in_decoded) AS extra_in_binary,
  (SELECT count(*) FROM raw_legacy WHERE NOT valid_uuid) AS invalid_uuid_rows,
  (SELECT count(*) FROM raw_legacy WHERE valid_uuid AND date_iso IS NULL) AS invalid_date_rows,
  (SELECT count(*) FROM raw_legacy WHERE valid_uuid AND date_iso IS NOT NULL AND status = 'UNMARKED') AS unmarked_legacy_rows,
  (SELECT cnt FROM dup_keys) AS duplicate_canonical_legacy_keys,
  (SELECT coalesce(max(coalesce(array_length(slot_day_offsets, 1), 0)), 0) FROM public.attendance_bitmaps) AS max_sessions_in_single_subject;
