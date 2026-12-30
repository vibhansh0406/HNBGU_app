-- Regression test for 20261230000000_phase9_notices_rls_initplan.sql
-- Verifies function grants/search_path, policy structure, and exact
-- authorization semantics across all roles (owner, active/suspended admin,
-- approved/unapproved/suspended moderator, CR, matching/other-campus/suspended
-- student, and missing profile). Safe: executes inside a rolled-back transaction.
BEGIN;

DO $$
DECLARE
  v_secdef boolean;
  v_cfg text[];
BEGIN
  SELECT prosecdef, proconfig
    INTO v_secdef, v_cfg
    FROM pg_catalog.pg_proc p
    JOIN pg_catalog.pg_namespace n ON n.oid = p.pronamespace
   WHERE n.nspname = 'public'
     AND p.proname = 'campusone_notice_reader_context';

  IF v_secdef IS DISTINCT FROM true THEN
    RAISE EXCEPTION 'campusone_notice_reader_context must be SECURITY DEFINER';
  END IF;
  IF NOT ('search_path=""' = ANY(coalesce(v_cfg, ARRAY[]::text[]))) AND NOT ('search_path=' = ANY(coalesce(v_cfg, ARRAY[]::text[]))) THEN
    RAISE EXCEPTION 'campusone_notice_reader_context must pin search_path='''', got: %', v_cfg;
  END IF;
  IF has_function_privilege('anon', 'public.campusone_notice_reader_context()', 'EXECUTE') THEN
    RAISE EXCEPTION 'anon must not execute campusone_notice_reader_context()';
  END IF;
  IF NOT has_function_privilege('authenticated', 'public.campusone_notice_reader_context()', 'EXECUTE') THEN
    RAISE EXCEPTION 'authenticated must be able to execute campusone_notice_reader_context()';
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM pg_catalog.pg_policies
     WHERE schemaname = 'public' AND tablename = 'notices' AND policyname = 'notices_hold_visibility'
       AND qual LIKE '%campusone_notice_reader_context%'
  ) THEN
    RAISE EXCEPTION 'notices_hold_visibility does not use campusone_notice_reader_context()';
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM pg_catalog.pg_policies
     WHERE schemaname = 'public' AND tablename = 'notices' AND policyname = 'notices_audience_target_visibility'
       AND qual LIKE '%campusone_notice_reader_context%'
  ) THEN
    RAISE EXCEPTION 'notices_audience_target_visibility does not use campusone_notice_reader_context()';
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM pg_catalog.pg_policies
     WHERE schemaname = 'public' AND tablename = 'notices'
       AND policyname IN ('notices_select_unified', 'notices_select_scoped')
       AND qual LIKE '%campusone_notice_reader_context%'
  ) THEN
    RAISE EXCEPTION 'notices SELECT policy does not use campusone_notice_reader_context()';
  END IF;
  IF EXISTS (
    SELECT 1 FROM pg_catalog.pg_policies
    WHERE schemaname='public' AND tablename='notices'
      AND policyname='notices_owner_manage'
      AND (qual NOT LIKE '%SELECT%campusone_is_owner%'
        OR qual NOT LIKE '%SELECT%campusone_caller_role%'
        OR with_check NOT LIKE '%SELECT%campusone_is_owner%'
        OR with_check NOT LIKE '%SELECT%campusone_caller_role%')
  ) THEN
    RAISE EXCEPTION 'owner_manage request identity not cached in both clauses';
  END IF;
END $$;

-- Seed synthetic users and notices (rolled back at end of test).
INSERT INTO auth.users(id, email) VALUES
  ('b2b52ade-0fcc-4e1d-9c39-ca284789c960', 'p9-owner@example.invalid'),
  ('d9000000-0000-4000-8000-000000000001', 'p9-admin@example.invalid'),
  ('d9000000-0000-4000-8000-000000000002', 'p9-admin-sus@example.invalid'),
  ('d9000000-0000-4000-8000-000000000003', 'p9-mod-ok@example.invalid'),
  ('d9000000-0000-4000-8000-000000000004', 'p9-mod-no@example.invalid'),
  ('d9000000-0000-4000-8000-000000000005', 'p9-mod-sus@example.invalid'),
  ('d9000000-0000-4000-8000-000000000006', 'p9-cr@example.invalid'),
  ('d9000000-0000-4000-8000-000000000007', 'p9-stu-a@example.invalid'),
  ('d9000000-0000-4000-8000-000000000008', 'p9-stu-b@example.invalid'),
  ('d9000000-0000-4000-8000-000000000099', 'p9-missing@example.invalid')
ON CONFLICT (id) DO NOTHING;

ALTER TABLE public.profiles DISABLE TRIGGER USER;
INSERT INTO public.profiles(id, email, role, college_id, college_name, course_id, semester, section, is_moderator_approved, is_suspended) VALUES
  ('b2b52ade-0fcc-4e1d-9c39-ca284789c960', 'p9-owner@example.invalid', 'SUPER_ADMIN', 'hnbgu', 'Birla Campus, Srinagar (Garhwal)', 'bsc_cs', 1, 'A', true, false),
  ('d9000000-0000-4000-8000-000000000001', 'p9-admin@example.invalid', 'ADMIN', 'hnbgu', 'Birla Campus, Srinagar (Garhwal)', 'bsc_cs', 1, 'A', true, false),
  ('d9000000-0000-4000-8000-000000000002', 'p9-admin-sus@example.invalid', 'ADMIN', 'hnbgu', 'Birla Campus, Srinagar (Garhwal)', 'bsc_cs', 1, 'A', true, true),
  ('d9000000-0000-4000-8000-000000000003', 'p9-mod-ok@example.invalid', 'MODERATOR', 'hnbgu', 'Birla Campus, Srinagar (Garhwal)', 'bsc_cs', 3, 'A', true, false),
  ('d9000000-0000-4000-8000-000000000004', 'p9-mod-no@example.invalid', 'MODERATOR', 'hnbgu', 'Birla Campus, Srinagar (Garhwal)', 'bsc_cs', 3, 'A', false, false),
  ('d9000000-0000-4000-8000-000000000005', 'p9-mod-sus@example.invalid', 'MODERATOR', 'hnbgu', 'Birla Campus, Srinagar (Garhwal)', 'bsc_cs', 3, 'A', true, true),
  ('d9000000-0000-4000-8000-000000000006', 'p9-cr@example.invalid', 'CR', 'hnbgu', 'Birla Campus, Srinagar (Garhwal)', 'bsc_cs', 3, 'A', false, false),
  ('d9000000-0000-4000-8000-000000000007', 'p9-stu-a@example.invalid', 'STUDENT', 'hnbgu', 'Birla Campus, Srinagar (Garhwal)', 'bsc_cs', 3, 'A', false, false),
  ('d9000000-0000-4000-8000-000000000008', 'p9-stu-b@example.invalid', 'STUDENT', 'chauras', 'Chauras Campus, Srinagar (Garhwal)', 'btech_cse', 5, 'B', false, false)
ON CONFLICT (id) DO UPDATE SET
  role = EXCLUDED.role,
  college_id = EXCLUDED.college_id,
  college_name = EXCLUDED.college_name,
  course_id = EXCLUDED.course_id,
  semester = EXCLUDED.semester,
  section = EXCLUDED.section,
  is_moderator_approved = EXCLUDED.is_moderator_approved,
  is_suspended = EXCLUDED.is_suspended;
ALTER TABLE public.profiles ENABLE TRIGGER USER;
-- campusone_on_auth_user_created auto-provisions a STUDENT profile on auth.users insert;
-- remove it for the synthetic missing-profile actor so case 10 tests fail-closed behavior.
DELETE FROM public.profiles WHERE id = 'd9000000-0000-4000-8000-000000000099';

ALTER TABLE public.notices DISABLE TRIGGER USER;
INSERT INTO public.notices(id, section_key, title, body, is_hidden, is_official, author_uid, posted_by, created_at, audience, source_origin) VALUES
  ('p9_n_global_auto', 'global', 'Auto notice', 'Body', false, true, '', NULL, 1760000001000, '{}'::jsonb, 'HNBGU_AUTO'),
  ('p9_n_hidden', 'global', 'Hidden notice', 'Body', true, false, 'd9000000-0000-4000-8000-000000000001', NULL, 1760000002000, '{}'::jsonb, 'MANUAL'),
  ('p9_n_hnbgu_sec', 'hnbgu_bsc_cs_sem3_secA', 'Section notice', 'Body', false, false, 'd9000000-0000-4000-8000-000000000006', NULL, 1760000003000, '{}'::jsonb, 'MANUAL'),
  ('p9_n_chauras_sec', 'chauras_btech_cse_sem5_secB', 'Chauras notice', 'Body', false, false, 'd9000000-0000-4000-8000-000000000008', NULL, 1760000004000, '{}'::jsonb, 'MANUAL'),
  ('p9_n_target_stu_a', 'global', 'Targeted A', 'Body', false, false, 'd9000000-0000-4000-8000-000000000001', NULL, 1760000005000,
    '{"isEntireUniversity":false,"allCampuses":false,"campuses":["Birla Campus, Srinagar (Garhwal)"],"allCourses":false,"courseIds":["bsc_cs"],"allSemesters":false,"semesters":["3"],"allSections":false,"sections":["A"]}'::jsonb, 'MANUAL'),
  ('p9_n_target_stu_b', 'global', 'Targeted B', 'Body', false, false, 'd9000000-0000-4000-8000-000000000008', NULL, 1760000006000,
    '{"isEntireUniversity":false,"allCampuses":false,"campuses":["Chauras Campus, Srinagar (Garhwal)"],"allCourses":false,"courseIds":["btech_cse"],"allSemesters":false,"semesters":["5"],"allSections":false,"sections":["B"]}'::jsonb, 'MANUAL'),
  ('p9_n_target_wrong_campus', 'global', 'Targeted Chauras by HNBGU author', 'Body', false, false, 'd9000000-0000-4000-8000-000000000001', NULL, 1760000006500,
    '{"isEntireUniversity":false,"allCampuses":false,"campuses":["Chauras Campus, Srinagar (Garhwal)"],"allCourses":true,"courseIds":[],"allSemesters":true,"semesters":[],"allSections":true,"sections":[]}'::jsonb, 'MANUAL'),
  ('p9_n_posted_by_fb', 'global', 'Posted by fallback', 'Body', false, false, 'not-a-uuid', 'd9000000-0000-4000-8000-000000000001', 1760000007000, '{}'::jsonb, 'MANUAL')
ON CONFLICT (id) DO NOTHING;
ALTER TABLE public.notices ENABLE TRIGGER USER;

-- Assert the migration itself removed legacy permissive policies (never mask them in tests).
DO $$
DECLARE
  v_legacy text[];
BEGIN
  SELECT array_agg(policyname ORDER BY policyname)
    INTO v_legacy
    FROM pg_catalog.pg_policies
   WHERE schemaname = 'public'
     AND tablename = 'notices'
     AND policyname IN ('campusone_read_notices', 'notices_select', 'campusone_staff_write_notices');
  IF v_legacy IS NOT NULL THEN
    RAISE EXCEPTION 'Legacy permissive notices policies still present: %', v_legacy;
  END IF;
END $$;

SET LOCAL ROLE authenticated;

DO $$
DECLARE
  v_ids text[];
  v_has_unified boolean;
BEGIN
  SELECT EXISTS (
    SELECT 1 FROM pg_catalog.pg_policies
     WHERE schemaname = 'public' AND tablename = 'notices' AND policyname = 'notices_select_unified'
  ) INTO v_has_unified;

  -- 1. Student A (hnbgu bsc_cs sem3 A)
  PERFORM set_config('request.jwt.claim.sub', 'd9000000-0000-4000-8000-000000000007', true);
  PERFORM set_config('request.jwt.claim.role', 'authenticated', true);
  PERFORM set_config('request.jwt.claims', '{"sub":"d9000000-0000-4000-8000-000000000007","role":"authenticated"}', true);
  SELECT coalesce(array_agg(id ORDER BY id), ARRAY[]::text[]) INTO v_ids
    FROM public.notices WHERE id LIKE 'p9_n_%';
  IF v_ids IS DISTINCT FROM ARRAY['p9_n_global_auto','p9_n_hnbgu_sec','p9_n_posted_by_fb','p9_n_target_stu_a'] THEN
    RAISE EXCEPTION 'Student A visibility mismatch: %', v_ids;
  END IF;

  -- 2. Student B (chauras btech_cse sem5 B)
  PERFORM set_config('request.jwt.claim.sub', 'd9000000-0000-4000-8000-000000000008', true);
  PERFORM set_config('request.jwt.claims', '{"sub":"d9000000-0000-4000-8000-000000000008","role":"authenticated"}', true);
  SELECT coalesce(array_agg(id ORDER BY id), ARRAY[]::text[]) INTO v_ids
    FROM public.notices WHERE id LIKE 'p9_n_%';
  IF v_ids IS DISTINCT FROM ARRAY['p9_n_chauras_sec','p9_n_global_auto','p9_n_target_stu_b'] THEN
    RAISE EXCEPTION 'Student B visibility mismatch: %', v_ids;
  END IF;

  -- 3. CR (hnbgu bsc_cs sem3 A): sees own-college global/section notices, not hidden, not chauras, not HNBGU_AUTO
  PERFORM set_config('request.jwt.claim.sub', 'd9000000-0000-4000-8000-000000000006', true);
  PERFORM set_config('request.jwt.claims', '{"sub":"d9000000-0000-4000-8000-000000000006","role":"authenticated"}', true);
  SELECT coalesce(array_agg(id ORDER BY id), ARRAY[]::text[]) INTO v_ids
    FROM public.notices WHERE id LIKE 'p9_n_%';
  IF v_ids IS DISTINCT FROM ARRAY['p9_n_hnbgu_sec','p9_n_posted_by_fb','p9_n_target_stu_a','p9_n_target_wrong_campus'] THEN
    RAISE EXCEPTION 'CR visibility mismatch: %', v_ids;
  END IF;
  UPDATE public.notices SET title = 'blocked' WHERE id IN ('p9_n_chauras_sec', 'p9_n_global_auto');
  IF FOUND THEN
    RAISE EXCEPTION 'CR was able to UPDATE cross-campus or HNBGU_AUTO notice';
  END IF;
  DELETE FROM public.notices WHERE id IN ('p9_n_chauras_sec', 'p9_n_global_auto');
  IF FOUND THEN
    RAISE EXCEPTION 'CR was able to DELETE cross-campus or HNBGU_AUTO notice';
  END IF;

  -- 4. Approved active moderator: sees hidden + own-college + non-official global target_stu_b
  --    (+ p9_n_global_auto ONLY when hosted notices_approved_moderator_global_auto_select branch is preserved)
  PERFORM set_config('request.jwt.claim.sub', 'd9000000-0000-4000-8000-000000000003', true);
  PERFORM set_config('request.jwt.claims', '{"sub":"d9000000-0000-4000-8000-000000000003","role":"authenticated"}', true);
  SELECT coalesce(array_agg(id ORDER BY id), ARRAY[]::text[]) INTO v_ids
    FROM public.notices WHERE id LIKE 'p9_n_%';
  IF EXISTS (
    SELECT 1 FROM pg_catalog.pg_policies
     WHERE schemaname = 'public' AND tablename = 'notices'
       AND policyname = 'notices_select_unified'
       AND qual LIKE '%is_moderator_approved%'
  ) THEN
    IF v_ids IS DISTINCT FROM ARRAY['p9_n_global_auto','p9_n_hidden','p9_n_hnbgu_sec','p9_n_posted_by_fb','p9_n_target_stu_a','p9_n_target_stu_b','p9_n_target_wrong_campus'] THEN
      RAISE EXCEPTION 'Approved moderator visibility mismatch (with hosted global_auto branch): %', v_ids;
    END IF;
  ELSIF v_ids IS DISTINCT FROM ARRAY['p9_n_hidden','p9_n_hnbgu_sec','p9_n_posted_by_fb','p9_n_target_stu_a','p9_n_target_stu_b','p9_n_target_wrong_campus'] THEN
    RAISE EXCEPTION 'Approved moderator visibility mismatch: %', v_ids;
  END IF;

  -- 5. Unapproved moderator: cannot see hidden
  PERFORM set_config('request.jwt.claim.sub', 'd9000000-0000-4000-8000-000000000004', true);
  PERFORM set_config('request.jwt.claims', '{"sub":"d9000000-0000-4000-8000-000000000004","role":"authenticated"}', true);
  SELECT coalesce(array_agg(id ORDER BY id), ARRAY[]::text[]) INTO v_ids
    FROM public.notices WHERE id LIKE 'p9_n_%';
  IF v_ids IS DISTINCT FROM ARRAY['p9_n_hnbgu_sec','p9_n_posted_by_fb','p9_n_target_stu_a','p9_n_target_stu_b','p9_n_target_wrong_campus'] THEN
    RAISE EXCEPTION 'Unapproved moderator visibility mismatch: %', v_ids;
  END IF;

  -- 6. Suspended moderator: cannot see hidden
  PERFORM set_config('request.jwt.claim.sub', 'd9000000-0000-4000-8000-000000000005', true);
  PERFORM set_config('request.jwt.claims', '{"sub":"d9000000-0000-4000-8000-000000000005","role":"authenticated"}', true);
  SELECT coalesce(array_agg(id ORDER BY id), ARRAY[]::text[]) INTO v_ids
    FROM public.notices WHERE id LIKE 'p9_n_%';
  IF v_ids IS DISTINCT FROM ARRAY['p9_n_hnbgu_sec','p9_n_posted_by_fb','p9_n_target_stu_a','p9_n_target_stu_b','p9_n_target_wrong_campus'] THEN
    RAISE EXCEPTION 'Suspended moderator visibility mismatch: %', v_ids;
  END IF;

  -- 7. Active admin (with owner_manage): sees all 8
  PERFORM set_config('request.jwt.claim.sub', 'd9000000-0000-4000-8000-000000000001', true);
  PERFORM set_config('request.jwt.claims', '{"sub":"d9000000-0000-4000-8000-000000000001","role":"authenticated"}', true);
  SELECT coalesce(array_agg(id ORDER BY id), ARRAY[]::text[]) INTO v_ids
    FROM public.notices WHERE id LIKE 'p9_n_%';
  IF v_ids IS DISTINCT FROM ARRAY['p9_n_chauras_sec','p9_n_global_auto','p9_n_hidden','p9_n_hnbgu_sec','p9_n_posted_by_fb','p9_n_target_stu_a','p9_n_target_stu_b','p9_n_target_wrong_campus'] THEN
    RAISE EXCEPTION 'Active admin visibility mismatch: %', v_ids;
  END IF;

  -- 8. Suspended admin: cannot see hidden, still matches owner_manage for non-hidden
  PERFORM set_config('request.jwt.claim.sub', 'd9000000-0000-4000-8000-000000000002', true);
  PERFORM set_config('request.jwt.claims', '{"sub":"d9000000-0000-4000-8000-000000000002","role":"authenticated"}', true);
  SELECT coalesce(array_agg(id ORDER BY id), ARRAY[]::text[]) INTO v_ids
    FROM public.notices WHERE id LIKE 'p9_n_%';
  IF v_ids IS DISTINCT FROM ARRAY['p9_n_chauras_sec','p9_n_global_auto','p9_n_hnbgu_sec','p9_n_posted_by_fb','p9_n_target_stu_a','p9_n_target_stu_b','p9_n_target_wrong_campus'] THEN
    RAISE EXCEPTION 'Suspended admin visibility mismatch: %', v_ids;
  END IF;

  -- 9. Owner: sees all 8
  PERFORM set_config('request.jwt.claim.sub', 'b2b52ade-0fcc-4e1d-9c39-ca284789c960', true);
  PERFORM set_config('request.jwt.claims', '{"sub":"b2b52ade-0fcc-4e1d-9c39-ca284789c960","role":"authenticated"}', true);
  SELECT coalesce(array_agg(id ORDER BY id), ARRAY[]::text[]) INTO v_ids
    FROM public.notices WHERE id LIKE 'p9_n_%';
  IF v_ids IS DISTINCT FROM ARRAY['p9_n_chauras_sec','p9_n_global_auto','p9_n_hidden','p9_n_hnbgu_sec','p9_n_posted_by_fb','p9_n_target_stu_a','p9_n_target_stu_b','p9_n_target_wrong_campus'] THEN
    RAISE EXCEPTION 'Owner visibility mismatch: %', v_ids;
  END IF;

  -- 10. Missing profile: fails closed (0 rows)
  PERFORM set_config('request.jwt.claim.sub', 'd9000000-0000-4000-8000-000000000099', true);
  PERFORM set_config('request.jwt.claims', '{"sub":"d9000000-0000-4000-8000-000000000099","role":"authenticated"}', true);
  SELECT coalesce(array_agg(id ORDER BY id), ARRAY[]::text[]) INTO v_ids
    FROM public.notices WHERE id LIKE 'p9_n_%';
  IF array_length(v_ids, 1) IS NOT NULL THEN
    RAISE EXCEPTION 'Missing profile leaked rows: %', v_ids;
  END IF;

  -- Also note whether consolidated or unconsolidated path was tested
  RAISE NOTICE 'phase9_notices_rls_initplan passed (consolidated=%).', v_has_unified;
END $$;

RESET ROLE;
ROLLBACK;
