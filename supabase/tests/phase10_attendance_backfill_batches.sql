-- CI-only, disposable DB regression: seed legacy-only rows and stale mirror,
-- run separate committed batches, and repeat the first batch after a simulated
-- interruption. Do not run this fixture against production or real student data.
\set ON_ERROR_STOP on
BEGIN;
INSERT INTO auth.users(id,email) VALUES
 ('e9100000-0000-4000-8000-000000000001','phase10-a@example.invalid'),
 ('e9100000-0000-4000-8000-000000000002','phase10-b@example.invalid');
INSERT INTO public.profiles(id,email,role,is_suspended) VALUES
 ('e9100000-0000-4000-8000-000000000001','phase10-a@example.invalid','STUDENT',false),
 ('e9100000-0000-4000-8000-000000000002','phase10-b@example.invalid','STUDENT',false)
ON CONFLICT (id) DO NOTHING;
SET LOCAL campusone.skip_legacy_mirror='1';
INSERT INTO public.attendance_logs(id,user_id,subject_id,date_iso,status,note,updated_at) VALUES
 ('phase10_a_2026-09-01_p1 ','e9100000-0000-4000-8000-000000000001','phase10_a','2026-09-01','ABSENT','old',1),
 ('phase10_a_2026-09-01_p1','e9100000-0000-4000-8000-000000000001','phase10_a','2026-09-01','PRESENT','new',2),
 ('phase10_b_2026-09-02_p2','e9100000-0000-4000-8000-000000000002','phase10_b','2026-09-02','CANCELLED','fresh note',3);
SELECT public.campusone_upsert_attendance_session_internal(
 'e9100000-0000-4000-8000-000000000001','phase10_a',262::smallint,'2026-09-03','stale',2::smallint,'stale');
COMMIT;

\set legacy_authoritative 1
\set batch_users 1
\set after_user 'e9100000-0000-4000-8000-000000000000'
\ir ../scripts/attendance_backfill.sql
-- Same cursor, simulating interruption after DB commit but before the client
-- persisted its checkpoint. Journal/version must not advance.
CREATE TEMP TABLE phase10_versions AS SELECT user_id,subject_idx,sem_key,version
 FROM public.attendance_bitmaps WHERE user_id='e9100000-0000-4000-8000-000000000001';
\ir ../scripts/attendance_backfill.sql
DO $$
BEGIN
 IF EXISTS (SELECT * FROM phase10_versions EXCEPT ALL
    SELECT user_id,subject_idx,sem_key,version FROM public.attendance_bitmaps
    WHERE user_id='e9100000-0000-4000-8000-000000000001') THEN
   RAISE EXCEPTION 'repeated batch modified correct bitmaps';
 END IF;
 IF EXISTS (SELECT 1 FROM public.attendance_bitmaps WHERE user_id='e9100000-0000-4000-8000-000000000002') THEN
   RAISE EXCEPTION 'batch crossed configured user boundary';
 END IF;
END $$;
\set after_user 'e9100000-0000-4000-8000-000000000001'
\ir ../scripts/attendance_backfill.sql
\set after_user 'e9100000-0000-4000-8000-000000000002'
\ir ../scripts/attendance_backfill.sql
DO $$
BEGIN
 IF (SELECT count(*) FROM public.attendance_logs WHERE user_id LIKE 'e9100000-%') <> 3 THEN
   RAISE EXCEPTION 'legacy records were changed';
 END IF;
 IF (SELECT sum(total_cnt) FROM public.attendance_bitmaps WHERE user_id='e9100000-0000-4000-8000-000000000001') <> 1 THEN
   RAISE EXCEPTION 'canonical duplicate or stale session not reconciled';
 END IF;
 IF NOT EXISTS (SELECT 1 FROM public.attendance_bitmaps WHERE user_id='e9100000-0000-4000-8000-000000000002') THEN
   RAISE EXCEPTION 'resume skipped second user';
 END IF;
 IF NOT EXISTS (SELECT 1 FROM public.attendance_journal WHERE user_id='e9100000-0000-4000-8000-000000000002' AND note='fresh note' AND new_state=3) THEN
   RAISE EXCEPTION 'set-based fresh-user path lost journal note';
 END IF;
END $$;
\ir ../scripts/attendance_parity_check.sql
