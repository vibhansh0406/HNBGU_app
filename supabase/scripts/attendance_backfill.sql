-- ============================================================================
-- CampusOne Phase 5 — Complete Per-Session Historical Attendance Backfill
-- Populates EVERY bit-slot, exact date_iso offset, slot_id (multiple classes/day),
-- notes/corrections in attendance_journal, and supports >128 sessions (up to 1024).
-- Idempotent & non-destructive: does NOT alter or delete public.attendance_logs.
-- ============================================================================

BEGIN;
SET LOCAL campusone.skip_legacy_mirror = '1';

-- 1. Assign deterministic subject_idx per student (idempotent for newly added subjects)
WITH existing_max AS (
  SELECT user_id, coalesce(max(subject_idx), -1)::int AS max_idx
  FROM public.attendance_subject_map
  GROUP BY user_id
),
missing_subjects AS (
  SELECT DISTINCT l.user_id::uuid AS uid, l.subject_id
  FROM public.attendance_logs l
  LEFT JOIN public.attendance_subject_map m
    ON m.user_id = l.user_id::uuid AND m.subject_id = l.subject_id
  WHERE l.user_id ~ '^[0-9a-fA-F-]{36}$' AND m.user_id IS NULL
)
INSERT INTO public.attendance_subject_map (user_id, subject_id, subject_idx)
SELECT
  ms.uid,
  ms.subject_id,
  (coalesce(em.max_idx, -1) + row_number() OVER (PARTITION BY ms.uid ORDER BY ms.subject_id))::smallint
FROM missing_subjects ms
LEFT JOIN existing_max em ON em.user_id = ms.uid
ON CONFLICT (user_id, subject_id) DO NOTHING;

-- 2. Recompute exact bit-packed slots bytea + slot_day_offsets + slot_keys for every student × subject
WITH ranked AS (
  SELECT
    l.user_id::uuid AS uid,
    m.subject_idx,
    l.subject_id,
    l.date_iso,
    (l.date_iso::date - DATE '1970-01-01' - 20454)::smallint AS day_offset,
    coalesce(nullif(replace(l.id, l.subject_id || '_' || l.date_iso || '_', ''), ''), 'default') AS slot_key,
    (row_number() OVER (PARTITION BY l.user_id, l.subject_id ORDER BY l.date_iso ASC, l.id ASC) - 1)::int AS slot_idx,
    CASE upper(coalesce(l.status, ''))
      WHEN 'ABSENT' THEN 1
      WHEN 'PRESENT' THEN 2
      WHEN 'CANCELLED' THEN 3
      WHEN 'CANCELED' THEN 3
      ELSE 0
    END AS state,
    coalesce(l.note, '') AS note
  FROM public.attendance_logs l
  JOIN public.attendance_subject_map m
    ON m.user_id = l.user_id::uuid AND m.subject_id = l.subject_id
  WHERE l.user_id ~ '^[0-9a-fA-F-]{36}$'
),
byte_vals AS (
  SELECT
    uid,
    subject_idx,
    (slot_idx / 4) AS byte_idx,
    bit_or((state & 3) << ((slot_idx % 4) * 2)) AS byte_val
  FROM ranked
  WHERE slot_idx < 1024
  GROUP BY uid, subject_idx, (slot_idx / 4)
),
meta AS (
  SELECT
    uid,
    subject_idx,
    262::smallint AS sem_key,
    greatest(32, (((max(slot_idx) / 4) / 32) + 1) * 32) AS byte_len,
    array_agg(day_offset ORDER BY slot_idx) AS slot_day_offsets,
    array_agg(slot_key ORDER BY slot_idx) AS slot_keys,
    count(*) FILTER (WHERE state = 2)::smallint AS present_cnt,
    count(*) FILTER (WHERE state IN (1, 2))::smallint AS total_cnt
  FROM ranked
  WHERE slot_idx < 1024
  GROUP BY uid, subject_idx
),
packed AS (
  SELECT
    m.uid,
    m.subject_idx,
    m.sem_key,
    decode(
      string_agg(lpad(to_hex(coalesce(b.byte_val, 0)), 2, '0'), '' ORDER BY g.bidx),
      'hex'
    ) AS slots,
    m.slot_day_offsets,
    m.slot_keys,
    m.present_cnt,
    m.total_cnt
  FROM meta m
  CROSS JOIN LATERAL generate_series(0, m.byte_len - 1) AS g(bidx)
  LEFT JOIN byte_vals b
    ON b.uid = m.uid AND b.subject_idx = m.subject_idx AND b.byte_idx = g.bidx
  GROUP BY m.uid, m.subject_idx, m.sem_key, m.slot_day_offsets, m.slot_keys, m.present_cnt, m.total_cnt
)
INSERT INTO public.attendance_bitmaps (
  user_id, subject_idx, sem_key, slots, base_epoch_day, slot_day_offsets, slot_keys,
  present_cnt, total_cnt, version, updated_at
)
SELECT
  uid, subject_idx, sem_key, slots, 20454, slot_day_offsets, slot_keys,
  present_cnt, total_cnt, 1, (extract(epoch from now()) * 1000)::bigint
FROM packed
ON CONFLICT (user_id, subject_idx, sem_key) DO UPDATE SET
  slots = EXCLUDED.slots,
  base_epoch_day = EXCLUDED.base_epoch_day,
  slot_day_offsets = EXCLUDED.slot_day_offsets,
  slot_keys = EXCLUDED.slot_keys,
  present_cnt = EXCLUDED.present_cnt,
  total_cnt = EXCLUDED.total_cnt,
  updated_at = EXCLUDED.updated_at;

-- 3. Backfill sparse notes into attendance_journal (idempotent)
INSERT INTO public.attendance_journal (user_id, subject_idx, sem_key, slot_idx, prev_state, new_state, note)
SELECT
  r.uid,
  r.subject_idx,
  262::smallint,
  r.slot_idx::smallint,
  0::smallint,
  r.state::smallint,
  left(r.note, 240)
FROM (
  SELECT
    l.user_id::uuid AS uid,
    m.subject_idx,
    (row_number() OVER (PARTITION BY l.user_id, l.subject_id ORDER BY l.date_iso ASC, l.id ASC) - 1)::int AS slot_idx,
    CASE upper(coalesce(l.status, ''))
      WHEN 'ABSENT' THEN 1 WHEN 'PRESENT' THEN 2 WHEN 'CANCELLED' THEN 3 WHEN 'CANCELED' THEN 3 ELSE 0
    END AS state,
    coalesce(l.note, '') AS note
  FROM public.attendance_logs l
  JOIN public.attendance_subject_map m
    ON m.user_id = l.user_id::uuid AND m.subject_id = l.subject_id
  WHERE l.user_id ~ '^[0-9a-fA-F-]{36}$'
) r
WHERE r.note <> '' AND r.slot_idx < 1024
  AND NOT EXISTS (
    SELECT 1 FROM public.attendance_journal j
    WHERE j.user_id = r.uid AND j.subject_idx = r.subject_idx
      AND j.sem_key = 262 AND j.slot_idx = r.slot_idx AND j.note = left(r.note, 240)
  );

COMMIT;
