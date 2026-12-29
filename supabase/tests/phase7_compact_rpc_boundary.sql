-- Isolated CI only, all fixture writes rolled back. Never execute on live DB.
BEGIN;
INSERT INTO auth.users(id,email) VALUES
 ('c7000000-0000-4000-8000-000000000001','phase7-active@example.invalid'),
 ('c7000000-0000-4000-8000-000000000002','phase7-suspended@example.invalid');
INSERT INTO public.profiles(id,email) VALUES
 ('c7000000-0000-4000-8000-000000000001','phase7-active@example.invalid'),
 ('c7000000-0000-4000-8000-000000000002','phase7-suspended@example.invalid') ON CONFLICT (id) DO NOTHING;
ALTER TABLE public.profiles DISABLE TRIGGER USER;
UPDATE public.profiles SET is_suspended=true WHERE id='c7000000-0000-4000-8000-000000000002';
ALTER TABLE public.profiles ENABLE TRIGGER USER;

DO $$
DECLARE t text;
BEGIN
  FOREACH t IN ARRAY ARRAY['attendance_bitmaps','attendance_subject_map','attendance_journal','notice_reads_buckets','notice_reads_compact'] LOOP
    IF has_table_privilege('authenticated','public.'||t,'INSERT,UPDATE,DELETE,TRUNCATE') OR
       has_table_privilege('anon','public.'||t,'INSERT,UPDATE,DELETE,TRUNCATE') THEN
       RAISE EXCEPTION 'Direct compact table mutation grant remains: %',t;
    END IF;
  END LOOP;
  IF has_function_privilege('authenticated','public.campusone_upsert_attendance_session_internal(uuid,text,smallint,text,text,smallint,text)','EXECUTE') OR
     has_function_privilege('anon','public.campusone_set_attendance_session(text,smallint,text,text,smallint,text)','EXECUTE') THEN
    RAISE EXCEPTION 'Private helper or anonymous session write exposed';
  END IF;
END $$;

SET LOCAL ROLE authenticated;
SELECT set_config('request.jwt.claim.sub','c7000000-0000-4000-8000-000000000001',true);
SELECT set_config('request.jwt.claims','{"sub":"c7000000-0000-4000-8000-000000000001","role":"authenticated"}',true);
DO $$
DECLARE snapshot jsonb;
BEGIN
  PERFORM public.campusone_set_attendance_session('phase7-subject',262::smallint,'2026-12-29','default',2::smallint,'CI note');
  PERFORM public.campusone_set_attendance_batch('[{"subject_id":"phase7-subject","sem_key":262,"date_iso":"2026-12-30","slot_id":"default","state":1}]'::jsonb);
  SELECT public.campusone_get_attendance_snapshot() INTO snapshot;
  IF (snapshot->0->>'present_cnt')::int IS DISTINCT FROM 1 OR (snapshot->0->>'total_cnt')::int IS DISTINCT FROM 2 OR jsonb_array_length(snapshot) IS DISTINCT FROM 1 THEN
    RAISE EXCEPTION 'Authorized compact session/batch write failed: %',snapshot;
  END IF;
  PERFORM public.campusone_mark_notices_read(ARRAY['00000000-0000-4000-8000-000000000017']);
  IF NOT EXISTS (SELECT 1 FROM public.notice_reads_buckets WHERE '00000000-0000-4000-8000-000000000017'=ANY(read_ids)) THEN
    RAISE EXCEPTION 'Authorized read-state RPC failed';
  END IF;
  PERFORM public.campusone_unmark_notice_read('00000000-0000-4000-8000-000000000017');
  IF EXISTS (SELECT 1 FROM public.notice_reads_buckets WHERE '00000000-0000-4000-8000-000000000017'=ANY(read_ids)) THEN
    RAISE EXCEPTION 'Authorized unread RPC failed';
  END IF;
  BEGIN
    INSERT INTO public.notice_reads_buckets(user_id,bucket_id,read_ids) VALUES(auth.uid(),0,ARRAY['bypass']);
    RAISE EXCEPTION 'Direct insert bypassed RPC';
  EXCEPTION WHEN insufficient_privilege THEN NULL; END;
  BEGIN
    PERFORM public.campusone_upsert_attendance_session_internal('c7000000-0000-4000-8000-000000000002','other',262::smallint,'2026-12-29','default',2::smallint,'');
    RAISE EXCEPTION 'Direct private helper call succeeded';
  EXCEPTION WHEN insufficient_privilege THEN NULL; END;
  BEGIN
    PERFORM public.campusone_set_attendance_session(repeat('a',257),262::smallint,'2026-12-29','default',2::smallint,'');
    RAISE EXCEPTION 'Oversized subject was accepted';
  EXCEPTION WHEN invalid_parameter_value THEN NULL; END;
  BEGIN
    PERFORM public.campusone_mark_notices_read(ARRAY[repeat('x',257)]);
    RAISE EXCEPTION 'Oversized notice ID was accepted';
  EXCEPTION WHEN invalid_parameter_value THEN NULL; END;
END $$;

SELECT set_config('request.jwt.claim.sub','c7000000-0000-4000-8000-000000000002',true);
SELECT set_config('request.jwt.claims','{"sub":"c7000000-0000-4000-8000-000000000002","role":"authenticated"}',true);
DO $$ BEGIN
  BEGIN
    PERFORM public.campusone_set_attendance_session('phase7-subject',262::smallint,'2026-12-29','default',2::smallint,'');
    RAISE EXCEPTION 'Suspended single-session RPC succeeded';
  EXCEPTION WHEN insufficient_privilege THEN NULL; END;
  BEGIN
    PERFORM public.campusone_set_attendance_batch('[]'::jsonb);
    RAISE EXCEPTION 'Suspended batch RPC succeeded';
  EXCEPTION WHEN insufficient_privilege THEN NULL; END;
END $$;
RESET ROLE;
ROLLBACK;
