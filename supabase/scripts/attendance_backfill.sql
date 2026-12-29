-- CampusOne attendance reconciliation: ONE bounded, independently committed batch.
-- Run only when legacy is authoritative and no compact-writing clients are active.
-- Use psql -X -v ON_ERROR_STOP=1 -v legacy_authoritative=1
--   -v after_user='' -v batch_users=20 -f supabase/scripts/attendance_backfill.sql
-- Repeat with next_cursor from the committed JSON result until done=true.
-- A failed transaction does not advance the cursor. Repeating is idempotent.
-- Legacy rows lack a semester key. 262 is the existing legacy compatibility
-- partition shared by the mirror trigger and Android DEFAULT_SEM_KEY, NOT the
-- student's current academic semester. Never guess a semester from a profile.
-- No legacy records are changed; non-legacy active partitions fail the batch.

\set ON_ERROR_STOP on
\if :{?legacy_authoritative}
\else
  \set legacy_authoritative 0
\endif
\if :{?after_user}
\else
  \set after_user ''
\endif
\if :{?batch_users}
\else
  \set batch_users 20
\endif

BEGIN;
SET LOCAL lock_timeout = '1s';
SET LOCAL statement_timeout = '20s';
SET LOCAL campusone.skip_legacy_mirror = '1';

CREATE TEMP TABLE c1_backfill_config ON COMMIT DROP AS
SELECT :'legacy_authoritative' = '1' AS confirmed,
       nullif(:'after_user', '')::uuid AS after_uid,
       :'batch_users'::integer AS batch_users;

DO $$
BEGIN
  IF NOT (SELECT confirmed AND batch_users BETWEEN 1 AND 50 FROM c1_backfill_config) THEN
    RAISE EXCEPTION 'Explicit legacy_authoritative=1 and batch_users between 1 and 50 required';
  END IF;
  IF NOT pg_try_advisory_xact_lock(hashtext('campusone_attendance_backfill')) THEN
    RAISE EXCEPTION 'Another backfill batch is running';
  END IF;
END $$;

-- Protect the authoritative rows against inserts, updates and deletes during
-- this short transaction. A busy writer causes a bounded failure, not a wait
-- for an entire university migration. Compact clients must remain disabled.
LOCK TABLE public.attendance_logs IN SHARE MODE;
LOCK TABLE public.attendance_bitmaps IN SHARE ROW EXCLUSIVE MODE;

-- Normalize once per raw identity, not per session; retain original keys so
-- the existing (user_id, date_iso) index can serve the batch row lookup.
CREATE TEMP TABLE c1_backfill_raw_users ON COMMIT DROP AS
SELECT raw_uid, CASE WHEN public.campusone_is_uuid(raw_uid)
                     THEN trim(raw_uid)::uuid END AS uid
FROM (SELECT DISTINCT user_id AS raw_uid FROM public.attendance_logs) r;
CREATE INDEX ON c1_backfill_raw_users(uid);

CREATE TEMP TABLE c1_backfill_users ON COMMIT DROP AS
SELECT uid FROM (
  SELECT uid FROM c1_backfill_raw_users WHERE uid IS NOT NULL
  UNION
  SELECT user_id FROM public.attendance_bitmaps
) u
CROSS JOIN c1_backfill_config c
WHERE c.after_uid IS NULL OR u.uid > c.after_uid
ORDER BY uid
LIMIT (SELECT batch_users FROM c1_backfill_config);

DO $$
BEGIN
  IF EXISTS (
    SELECT 1 FROM public.attendance_bitmaps b JOIN c1_backfill_users u ON u.uid=b.user_id
    CROSS JOIN LATERAL generate_series(0, coalesce(array_length(b.slot_day_offsets,1),0)-1) s(idx)
    WHERE b.sem_key <> 262 AND ((get_byte(b.slots,s.idx/4) >> ((s.idx%4)*2)) & 3) <> 0
  ) THEN
    RAISE EXCEPTION 'Active non-legacy semester partition found; no safe automatic mapping';
  END IF;
END $$;

CREATE TEMP TABLE c1_backfill_expected ON COMMIT DROP AS
WITH canonical AS (
  SELECT r.uid AS user_id, l.subject_id,
         public.campusone_attendance_canonical_date(l.date_iso) AS date_iso,
         public.campusone_attendance_slot_key(l.id,l.subject_id,l.date_iso) AS slot_key,
         CASE upper(trim(coalesce(l.status,'')))
           WHEN 'ABSENT' THEN 1::smallint WHEN 'PRESENT' THEN 2::smallint
           WHEN 'CANCELLED' THEN 3::smallint WHEN 'CANCELED' THEN 3::smallint
           ELSE 0::smallint END AS state,
         left(coalesce(l.note,''),240) AS note,
         coalesce(l.updated_at,0) AS updated_at, l.id
  FROM c1_backfill_users u
  JOIN c1_backfill_raw_users r ON r.uid=u.uid
  JOIN public.attendance_logs l ON l.user_id=r.raw_uid
)
SELECT DISTINCT ON (user_id,subject_id,date_iso,slot_key)
       user_id,subject_id,date_iso,slot_key,state,note
FROM canonical
WHERE date_iso IS NOT NULL AND state<>0
ORDER BY user_id,subject_id,date_iso,slot_key,updated_at DESC,id DESC;
CREATE UNIQUE INDEX ON c1_backfill_expected(user_id,subject_id,date_iso,slot_key);

-- Fast path for untouched users: allocate subject/slot indices once and build
-- bitmaps in sets. Existing compact state always uses the conservative helper.
-- The two other locks prevent a concurrent compact writer from creating a
-- subject mapping or journal between the eligibility check and insert.
LOCK TABLE public.attendance_subject_map IN SHARE ROW EXCLUSIVE MODE;
LOCK TABLE public.attendance_journal IN SHARE ROW EXCLUSIVE MODE;

CREATE TEMP TABLE c1_backfill_fast_users ON COMMIT DROP AS
SELECT u.uid FROM c1_backfill_users u
WHERE NOT EXISTS (SELECT 1 FROM public.attendance_subject_map m WHERE m.user_id=u.uid)
  AND NOT EXISTS (SELECT 1 FROM public.attendance_bitmaps b WHERE b.user_id=u.uid)
  AND NOT EXISTS (SELECT 1 FROM public.attendance_journal j WHERE j.user_id=u.uid);

CREATE TEMP TABLE c1_backfill_fast_sessions ON COMMIT DROP AS
SELECT e.*,
       (dense_rank() OVER(PARTITION BY e.user_id ORDER BY e.subject_id)-1)::smallint AS subject_idx,
       (row_number() OVER(PARTITION BY e.user_id,e.subject_id ORDER BY e.date_iso,e.slot_key)-1)::integer AS slot_idx,
       (e.date_iso::date-DATE '1970-01-01'-20454)::smallint AS day_offset
FROM c1_backfill_expected e JOIN c1_backfill_fast_users u ON u.uid=e.user_id;

DO $$
BEGIN
  IF EXISTS (SELECT 1 FROM c1_backfill_fast_sessions WHERE slot_idx>=1024 OR subject_idx>1000) THEN
    RAISE EXCEPTION 'Legacy subject/session count exceeds compact limits; no partial conversion';
  END IF;
END $$;

INSERT INTO public.attendance_subject_map(user_id,subject_id,subject_idx)
SELECT DISTINCT user_id,subject_id,subject_idx FROM c1_backfill_fast_sessions;

-- The packed bytes match the existing helper: low two bits = first session,
-- four sessions per byte, padded in 32-byte increments up to 256 bytes.
WITH session_groups AS (
  SELECT user_id,subject_idx,
    array_agg(day_offset ORDER BY slot_idx) AS offsets,
    array_agg(slot_key ORDER BY slot_idx) AS keys,
    count(*) FILTER(WHERE state=2)::smallint AS present_cnt,
    count(*) FILTER(WHERE state IN (1,2))::smallint AS total_cnt,
    count(*)::int AS version
  FROM c1_backfill_fast_sessions GROUP BY user_id,subject_idx
), bytes AS (
  SELECT user_id,subject_idx,slot_idx/4 AS byte_idx,
         sum(state::int << ((slot_idx%4)*2))::int AS packed
  FROM c1_backfill_fast_sessions GROUP BY user_id,subject_idx,slot_idx/4
), packed AS (
  SELECT user_id,subject_idx,string_agg(lpad(to_hex(packed),2,'0'),'' ORDER BY byte_idx) AS hex_data
  FROM bytes GROUP BY user_id,subject_idx
)
INSERT INTO public.attendance_bitmaps
 (user_id,subject_idx,sem_key,slots,base_epoch_day,slot_day_offsets,slot_keys,present_cnt,total_cnt,version,updated_at)
SELECT g.user_id,g.subject_idx,262::smallint,
       decode(rpad(p.hex_data,((length(p.hex_data)+63)/64)*64,'0'),'hex'),
       20454,g.offsets,g.keys,g.present_cnt,g.total_cnt,g.version,
       (extract(epoch FROM now())*1000)::bigint
FROM session_groups g JOIN packed p USING(user_id,subject_idx);

INSERT INTO public.attendance_journal(user_id,subject_idx,sem_key,slot_idx,prev_state,new_state,note)
SELECT user_id,subject_idx,262::smallint,slot_idx::smallint,0::smallint,state,note
FROM c1_backfill_fast_sessions WHERE note<>'';

CREATE TEMP VIEW c1_backfill_decoded AS
WITH latest_notes AS (
  SELECT DISTINCT ON (j.user_id,j.subject_idx,j.sem_key,j.slot_idx)
    j.user_id,j.subject_idx,j.sem_key,j.slot_idx,j.note
  FROM public.attendance_journal j JOIN c1_backfill_users u ON u.uid=j.user_id
  WHERE j.sem_key=262
  ORDER BY j.user_id,j.subject_idx,j.sem_key,j.slot_idx,j.id DESC
)
SELECT b.user_id,m.subject_id,
       to_char(DATE '1970-01-01'+(b.base_epoch_day+b.slot_day_offsets[s.idx+1]),'YYYY-MM-DD') AS date_iso,
       b.slot_keys[s.idx+1] AS slot_key,
       (((get_byte(b.slots,s.idx/4) >> ((s.idx%4)*2)) & 3))::smallint AS state,
       coalesce(n.note,'') AS note
FROM public.attendance_bitmaps b
JOIN c1_backfill_users u ON u.uid=b.user_id
JOIN public.attendance_subject_map m ON m.user_id=b.user_id AND m.subject_idx=b.subject_idx
CROSS JOIN LATERAL generate_series(0,coalesce(array_length(b.slot_day_offsets,1),0)-1) s(idx)
LEFT JOIN latest_notes n ON n.user_id=b.user_id AND n.subject_idx=b.subject_idx
 AND n.sem_key=b.sem_key AND n.slot_idx=s.idx
WHERE b.sem_key=262 AND ((get_byte(b.slots,s.idx/4) >> ((s.idx%4)*2)) & 3)<>0;

-- Set-based comparison first. Only real changes call the slot-index-preserving
-- upsert helper, avoiding rewrites of already-correct bitmap/journal rows.
CREATE TEMP TABLE c1_backfill_changes ON COMMIT DROP AS
SELECT d.user_id,d.subject_id,d.date_iso,d.slot_key,0::smallint AS state,''::text AS note
FROM c1_backfill_decoded d
WHERE NOT EXISTS (SELECT 1 FROM c1_backfill_expected e
 WHERE (e.user_id,e.subject_id,e.date_iso,e.slot_key)=(d.user_id,d.subject_id,d.date_iso,d.slot_key))
UNION ALL
SELECT e.* FROM c1_backfill_expected e
WHERE NOT EXISTS (SELECT 1 FROM c1_backfill_decoded d
 WHERE (e.user_id,e.subject_id,e.date_iso,e.slot_key,e.state,e.note)
     =(d.user_id,d.subject_id,d.date_iso,d.slot_key,d.state,d.note));

DO $$
DECLARE r record;
BEGIN
  FOR r IN SELECT * FROM c1_backfill_changes ORDER BY user_id,subject_id,date_iso,slot_key LOOP
    PERFORM public.campusone_upsert_attendance_session_internal(
      r.user_id,r.subject_id,262::smallint,r.date_iso,r.slot_key,r.state,r.note);
  END LOOP;
  IF EXISTS (
    (SELECT * FROM c1_backfill_expected EXCEPT ALL SELECT * FROM c1_backfill_decoded)
    UNION ALL
    (SELECT * FROM c1_backfill_decoded EXCEPT ALL SELECT * FROM c1_backfill_expected)
  ) THEN
    RAISE EXCEPTION 'Batch parity mismatch; transaction rolled back';
  END IF;
END $$;

SELECT json_build_object(
  'users', (SELECT count(*) FROM c1_backfill_users),
  'sessions', (SELECT count(*) FROM c1_backfill_expected),
  'changes', (SELECT count(*) FROM c1_backfill_changes)+(SELECT count(*) FROM c1_backfill_fast_sessions),
  'next_cursor', coalesce((SELECT max(uid::text) FROM c1_backfill_users), :'after_user'),
  'done', (SELECT count(*) FROM c1_backfill_users) < (SELECT batch_users FROM c1_backfill_config)
)::text AS batch_result \gset
DROP VIEW c1_backfill_decoded;
COMMIT;
\echo :batch_result
