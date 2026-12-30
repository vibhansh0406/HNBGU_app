-- Regression test for Phase 9 Task 3: Public-feed RPCs & privilege boundaries
-- Verifies anon has zero table access, SECURITY DEFINER hardening, explicit
-- column allowlists, and exclusion of hidden, private, targeted, manual, and
-- moderator-only rows. Runs inside a rolled-back transaction.
BEGIN;

DO $$
DECLARE
  v_fn record;
BEGIN
  IF has_table_privilege('anon', 'public.notices', 'SELECT,INSERT,UPDATE,DELETE,TRUNCATE') THEN
    RAISE EXCEPTION 'anon must not hold table privileges on public.notices';
  END IF;
  IF has_table_privilege('anon', 'public.academic_calendar_events', 'SELECT,INSERT,UPDATE,DELETE,TRUNCATE') THEN
    RAISE EXCEPTION 'anon must not hold table privileges on public.academic_calendar_events';
  END IF;
  IF has_function_privilege('anon', 'public.campusone_is_entire_university_audience(jsonb)', 'EXECUTE')
     OR has_function_privilege('authenticated', 'public.campusone_is_entire_university_audience(jsonb)', 'EXECUTE') THEN
    RAISE EXCEPTION 'campusone_is_entire_university_audience must remain private';
  END IF;

  FOR v_fn IN
    SELECT p.proname, p.prosecdef, p.proconfig
      FROM pg_catalog.pg_proc p
      JOIN pg_catalog.pg_namespace n ON n.oid = p.pronamespace
     WHERE n.nspname = 'public'
       AND p.proname IN ('campusone_public_notices', 'campusone_public_academic_calendar')
  LOOP
    IF v_fn.prosecdef IS DISTINCT FROM true THEN
      RAISE EXCEPTION '% must be SECURITY DEFINER', v_fn.proname;
    END IF;
    IF NOT ('search_path=""' = ANY(coalesce(v_fn.proconfig, ARRAY[]::text[])))
       AND NOT ('search_path=' = ANY(coalesce(v_fn.proconfig, ARRAY[]::text[]))) THEN
      RAISE EXCEPTION '% must pin search_path='''', got %', v_fn.proname, v_fn.proconfig;
    END IF;
  END LOOP;

  IF NOT has_function_privilege('anon', 'public.campusone_public_notices(integer)', 'EXECUTE')
     OR NOT has_function_privilege('anon', 'public.campusone_public_academic_calendar(integer)', 'EXECUTE') THEN
    RAISE EXCEPTION 'anon must be granted EXECUTE on public-feed RPCs';
  END IF;
END $$;

ALTER TABLE public.notices DISABLE TRIGGER USER;
INSERT INTO public.notices(id, section_key, title, body, is_hidden, is_official, author_uid, author_name, author_role, created_at, audience, source_origin, source_url) VALUES
  ('p9pub_ok', 'global', 'Public Official', 'Open to all', false, true, 'secret-uid-1', 'HNBGU Official', 'ADMIN', (extract(epoch from now())*1000)::bigint, '{"isEntireUniversity":true}'::jsonb, 'HNBGU_AUTO', 'https://hnbgu.ac.in/notice/1'),
  ('p9pub_hidden', 'global', 'Hidden', 'Held', true, true, 'secret-uid-2', 'HNBGU Official', 'ADMIN', (extract(epoch from now())*1000)::bigint, '{"isEntireUniversity":true}'::jsonb, 'HNBGU_AUTO', ''),
  ('p9pub_manual', 'global', 'Manual', 'Not auto', false, true, 'secret-uid-3', 'Mod Name', 'MODERATOR', (extract(epoch from now())*1000)::bigint, '{"isEntireUniversity":true}'::jsonb, 'MANUAL', ''),
  ('p9pub_unofficial', 'global', 'Unofficial Mod', 'Mod only', false, false, 'secret-uid-4', 'Mod Name', 'MODERATOR', (extract(epoch from now())*1000)::bigint, '{"isEntireUniversity":true}'::jsonb, 'HNBGU_AUTO', ''),
  ('p9pub_section', 'hnbgu_bsc_cs_sem3_secA', 'Section Private', 'Private', false, true, 'secret-uid-5', 'CR', 'CR', (extract(epoch from now())*1000)::bigint, '{"isEntireUniversity":true}'::jsonb, 'HNBGU_AUTO', ''),
  ('p9pub_targeted', 'global', 'Targeted Course', 'Narrowed', false, true, 'secret-uid-6', 'HNBGU Official', 'ADMIN', (extract(epoch from now())*1000)::bigint, '{"isEntireUniversity":true,"courseIds":["bsc_cs"]}'::jsonb, 'HNBGU_AUTO', ''),
  ('p9pub_false_flag', 'global', 'Flag False', 'Private', false, true, 'secret-uid-7', 'HNBGU Official', 'ADMIN', (extract(epoch from now())*1000)::bigint, '{"isEntireUniversity":false}'::jsonb, 'HNBGU_AUTO', ''),
  ('p9pub_str_flag', 'global', 'String Flag', 'Malformed', false, true, 'secret-uid-8', 'HNBGU Official', 'ADMIN', (extract(epoch from now())*1000)::bigint, '{"isEntireUniversity":"true"}'::jsonb, 'HNBGU_AUTO', '')
ON CONFLICT (id) DO NOTHING;
INSERT INTO public.notices(id,section_key,title,body,is_hidden,is_official,author_uid,author_name,author_role,created_at,audience,source_origin,source_url) VALUES
 ('p9pub_bad_array','global','Malformed','Private',false,true,'secret-uid-9','HNBGU Official','ADMIN',(extract(epoch from now())*1000)::bigint,'{"isEntireUniversity":true,"courseIds":"not-an-array"}'::jsonb,'HNBGU_AUTO',''),
 ('p9pub_unknown_selector','global','Future selector','Private',false,true,'secret-uid-10','HNBGU Official','ADMIN',(extract(epoch from now())*1000)::bigint,'{"isEntireUniversity":true,"departmentIds":["private"]}'::jsonb,'HNBGU_AUTO',''),
 ('p9pub_bad_flag','global','Bad flag','Private',false,true,'secret-uid-11','HNBGU Official','ADMIN',(extract(epoch from now())*1000)::bigint,'{"isEntireUniversity":true,"allCourses":"true"}'::jsonb,'HNBGU_AUTO','')
ON CONFLICT (id) DO NOTHING;
ALTER TABLE public.notices ENABLE TRIGGER USER;

INSERT INTO public.academic_calendar_events(
  source_key, source_document_key, title, description, event_date, event_type,
  audience, course_code, course_name, semester, source_url, source_page_url,
  source_hash, confidence, is_official
) VALUES
  ('p9cal_ok', 'doc_ok', 'University Holiday', 'All campuses', DATE '2026-12-25', 'HOLIDAY', '{"isEntireUniversity":true}'::jsonb, '', 'HNBGU', NULL, 'https://hnbgu.ac.in/cal.pdf', '', 'secret_hash_1', 0.99, true),
  ('p9cal_course', 'doc_c', 'Course Exam', 'Narrowed', DATE '2026-12-26', 'EXAM', '{"isEntireUniversity":true}'::jsonb, 'CS301', 'B.Sc. CS', NULL, 'https://hnbgu.ac.in/cal.pdf', '', 'secret_hash_2', 0.99, true),
  ('p9cal_sem', 'doc_s', 'Semester Exam', 'Narrowed', DATE '2026-12-27', 'EXAM', '{"isEntireUniversity":true}'::jsonb, '', 'HNBGU', 3, 'https://hnbgu.ac.in/cal.pdf', '', 'secret_hash_3', 0.99, true),
  ('p9cal_target', 'doc_t', 'Targeted', 'Narrowed', DATE '2026-12-28', 'DEADLINE', '{"isEntireUniversity":true,"campuses":["Birla Campus, Srinagar (Garhwal)"]}'::jsonb, '', 'HNBGU', NULL, 'https://hnbgu.ac.in/cal.pdf', '', 'secret_hash_4', 0.99, true),
  ('p9cal_unofficial', 'doc_u', 'Draft Event', 'Private', DATE '2026-12-29', 'DEADLINE', '{"isEntireUniversity":true}'::jsonb, '', 'HNBGU', NULL, 'https://hnbgu.ac.in/cal.pdf', '', 'secret_hash_5', 0.50, false)
ON CONFLICT (source_key) DO NOTHING;

SET LOCAL ROLE anon;

DO $$
DECLARE
  v_n_ids text[];
  v_c_keys text[];
  v_n_json jsonb;
  v_c_json jsonb;
BEGIN
  -- Direct anon table read MUST fail with insufficient_privilege
  BEGIN
    PERFORM 1 FROM public.notices LIMIT 1;
    RAISE EXCEPTION 'anon directly read public.notices';
  EXCEPTION WHEN insufficient_privilege THEN NULL; END;

  BEGIN
    PERFORM 1 FROM public.academic_calendar_events LIMIT 1;
    RAISE EXCEPTION 'anon directly read public.academic_calendar_events';
  EXCEPTION WHEN insufficient_privilege THEN NULL; END;

  SELECT coalesce(array_agg(id ORDER BY id), ARRAY[]::text[]) INTO v_n_ids
    FROM public.campusone_public_notices(100) WHERE id LIKE 'p9pub_%';
  IF v_n_ids IS DISTINCT FROM ARRAY['p9pub_ok'] THEN
    RAISE EXCEPTION 'Public notices leak or miss: %', v_n_ids;
  END IF;

  SELECT to_jsonb(r) INTO v_n_json
    FROM public.campusone_public_notices(100) r WHERE r.id = 'p9pub_ok';
  IF v_n_json ?| ARRAY['author_uid', 'posted_by', 'author_role', 'is_read', 'source_hash', 'notify_students', 'updated_at'] THEN
    RAISE EXCEPTION 'Sensitive/non-allowlisted column leaked in public notices RPC: %', v_n_json;
  END IF;

  SELECT coalesce(array_agg(source_key ORDER BY source_key), ARRAY[]::text[]) INTO v_c_keys
    FROM public.campusone_public_academic_calendar(200) WHERE source_key LIKE 'p9cal_%';
  IF v_c_keys IS DISTINCT FROM ARRAY['p9cal_ok'] THEN
    RAISE EXCEPTION 'Public calendar leak or miss: %', v_c_keys;
  END IF;

  SELECT to_jsonb(r) INTO v_c_json
    FROM public.campusone_public_academic_calendar(200) r WHERE r.source_key = 'p9cal_ok';
  IF v_c_json ?| ARRAY['source_hash', 'created_at'] THEN
    RAISE EXCEPTION 'Non-allowlisted column leaked in public calendar RPC: %', v_c_json;
  END IF;

  RAISE NOTICE 'phase9_public_feed_rpcs passed: strict filtering, allowlist, and anon table denial verified.';
END $$;

RESET ROLE;
ROLLBACK;
