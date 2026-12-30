-- Isolated staging/CI only. All fixture rows rolled back.
BEGIN;
INSERT INTO auth.users(id,email) VALUES
 ('e9130000-0000-4000-8000-000000000001','compact-compat-test@example.invalid'),
 ('e9130000-0000-4000-8000-000000000002','compact-compat-other@example.invalid');
INSERT INTO public.profiles(id,email,role,is_suspended) VALUES
 ('e9130000-0000-4000-8000-000000000001','compact-compat-test@example.invalid','STUDENT',false),
 ('e9130000-0000-4000-8000-000000000002','compact-compat-other@example.invalid','STUDENT',false)
 ON CONFLICT(id) DO NOTHING;
INSERT INTO public.attendance_logs(id,user_id,subject_id,date_iso,status,note) VALUES
 ('compat-unique_2026-12-30_slot1','e9130000-0000-4000-8000-000000000001','compat-unique','2026-12-30','PRESENT','note'),
 ('compat-other_2026-12-30_slot1','e9130000-0000-4000-8000-000000000002','compat-other','2026-12-30','ABSENT','private');
SELECT set_config('request.jwt.claim.sub','e9130000-0000-4000-8000-000000000001',true);
SELECT set_config('request.jwt.claims','{"sub":"e9130000-0000-4000-8000-000000000001","role":"authenticated"}',true);
SET LOCAL ROLE authenticated;
DO $$ DECLARE snap jsonb; BEGIN
  snap:=public.campusone_get_compatible_attendance_snapshot();
  IF jsonb_array_length(snap) IS DISTINCT FROM 1 OR snap->0->>'subject_id' IS DISTINCT FROM 'compat-unique'
    OR snap->0->>'present_cnt' IS DISTINCT FROM '1' THEN RAISE EXCEPTION 'compact attendance restore or isolation failed'; END IF;
  IF has_function_privilege('anon','public.campusone_get_compatible_attendance_snapshot()','EXECUTE')
    OR has_function_privilege('anon','public.campusone_get_compatible_notice_reads()','EXECUTE') THEN RAISE EXCEPTION 'anonymous access'; END IF;
  IF public.campusone_get_compatible_notice_reads()->>'ready' IS DISTINCT FROM 'true' THEN RAISE EXCEPTION 'empty receipt projection rejected'; END IF;
END $$;
UPDATE public.attendance_logs SET note='' WHERE id='compat-unique_2026-12-30_slot1';
DO $$ BEGIN
  IF public.campusone_get_compatible_attendance_snapshot() IS NULL THEN RAISE EXCEPTION 'note clear parity failed'; END IF;
END $$;
-- Direct compact-only mutation must never replace legacy data in the compatible reader.
SELECT public.campusone_set_attendance_session('compat-unique',262::smallint,'2026-12-30','slot1',1::smallint,'');
DO $$ BEGIN
  IF public.campusone_get_compatible_attendance_snapshot() IS NOT NULL THEN RAISE EXCEPTION 'drift not detected'; END IF;
END $$;
RESET ROLE;
-- The CI schema fixture deliberately has no hosted students/notices FKs.
-- Exercise the nested trigger there; hosted staging repeats the same test
-- with a scoped synthetic student and an existing staging notice.
DO $$ BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid='public.notice_reads'::regclass AND contype='f') THEN
    CREATE TEMP TABLE compat_nested_fixture(n uuid,u uuid);
    CREATE FUNCTION pg_temp.compat_nested_write() RETURNS trigger LANGUAGE plpgsql AS $body$
    BEGIN
      INSERT INTO public.notice_reads(notice_id,user_id) VALUES(NEW.n,NEW.u) ON CONFLICT DO NOTHING;
      RETURN NEW;
    END $body$;
    CREATE TRIGGER compat_nested_receipt AFTER INSERT ON compat_nested_fixture
      FOR EACH ROW EXECUTE FUNCTION pg_temp.compat_nested_write();
    INSERT INTO compat_nested_fixture VALUES ('e9130000-0000-4000-8000-000000000003','e9130000-0000-4000-8000-000000000001');
    IF public.campusone_get_compatible_notice_reads()->>'ready' IS DISTINCT FROM 'true'
      OR NOT EXISTS (SELECT 1 FROM public.notice_reads_buckets WHERE user_id='e9130000-0000-4000-8000-000000000001'
      AND 'e9130000-0000-4000-8000-000000000003'=ANY(read_ids)) THEN RAISE EXCEPTION 'nested receipt not mirrored'; END IF;
    DELETE FROM public.notice_reads WHERE notice_id='e9130000-0000-4000-8000-000000000003' AND user_id='e9130000-0000-4000-8000-000000000001';
    IF EXISTS (SELECT 1 FROM public.notice_reads_buckets WHERE user_id='e9130000-0000-4000-8000-000000000001'
      AND 'e9130000-0000-4000-8000-000000000003'=ANY(read_ids)) THEN RAISE EXCEPTION 'legacy receipt delete not mirrored'; END IF;
  END IF;
END $$;
ROLLBACK;
