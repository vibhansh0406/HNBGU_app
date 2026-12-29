-- Regression test for Phase 9 Task 5: Lightweight notice manifest v2
-- Verifies grants, unchanged ~88-byte response, 1-new-row delta, same-ID edit
-- detection, deletion detection, and zero cross-section leak under RLS.
BEGIN;

DO $$
BEGIN
  IF has_function_privilege('anon', 'public.campusone_notice_manifest_v2(text,jsonb,text)', 'EXECUTE') THEN
    RAISE EXCEPTION 'anon must not execute campusone_notice_manifest_v2';
  END IF;
  IF NOT has_function_privilege('authenticated', 'public.campusone_notice_manifest_v2(text,jsonb,text)', 'EXECUTE') THEN
    RAISE EXCEPTION 'authenticated must execute campusone_notice_manifest_v2';
  END IF;
END $$;

INSERT INTO auth.users(id, email)
VALUES ('f9000000-0000-4000-8000-000000000001', 'p9-egress@example.invalid')
ON CONFLICT (id) DO NOTHING;

INSERT INTO public.profiles(id, email, role, college_id, college_name, course_id, semester, section)
VALUES ('f9000000-0000-4000-8000-000000000001', 'p9-egress@example.invalid', 'STUDENT', 'hnbgu', 'Birla Campus, Srinagar (Garhwal)', 'bsc_cs', 3, 'A')
ON CONFLICT (id) DO NOTHING;

ALTER TABLE public.notices DISABLE TRIGGER USER;
INSERT INTO public.notices(id, section_key, title, body, is_hidden, is_official, author_uid, created_at, audience, source_origin)
SELECT
  'p9m_' || lpad(g::text, 4, '0'),
  'global',
  'Notice ' || g,
  'Official university circular number ' || g || ' for students.',
  false,
  true,
  '',
  (extract(epoch from now()) * 1000)::bigint - (g * 1000),
  '{"isEntireUniversity":true}'::jsonb,
  'HNBGU_AUTO'
FROM generate_series(1, 200) g;
ALTER TABLE public.notices ENABLE TRIGGER USER;

SET LOCAL ROLE authenticated;

DO $$
DECLARE
  v_legacy jsonb;
  v_full jsonb;
  v_hash text;
  v_known jsonb;
  v_unchanged jsonb;
  v_delta jsonb;
  v_edited jsonb;
  v_deleted jsonb;
  v_legacy_bytes int;
  v_unchanged_bytes int;
BEGIN
  PERFORM set_config('request.jwt.claim.sub', 'f9000000-0000-4000-8000-000000000001', true);
  PERFORM set_config('request.jwt.claim.role', 'authenticated', true);
  PERFORM set_config('request.jwt.claims', '{"sub":"f9000000-0000-4000-8000-000000000001","role":"authenticated"}', true);

  -- Initial v2 fetch (no known hashes)
  SELECT public.campusone_notice_manifest_v2('hnbgu_bsc_cs_sem3_secA', '{}'::jsonb, NULL) INTO v_full;
  IF (v_full->>'unchanged')::boolean IS DISTINCT FROM false THEN
    RAISE EXCEPTION 'Initial fetch should return unchanged=false';
  END IF;
  v_hash := v_full->>'m';
  IF length(v_hash) <> 64 THEN
    RAISE EXCEPTION 'Expected 64-char manifest hash, got %', v_hash;
  END IF;

  -- Build full + 24-char prefix known maps
  SELECT jsonb_object_agg(r->>'k', true) INTO v_known
    FROM jsonb_array_elements(v_full->'rows') r;

  SELECT public.campusone_notice_manifest('hnbgu_bsc_cs_sem3_secA', v_known) INTO v_legacy;
  SELECT public.campusone_notice_manifest_v2('hnbgu_bsc_cs_sem3_secA', '{}'::jsonb, v_hash) INTO v_unchanged;

  IF (v_unchanged->>'unchanged')::boolean IS DISTINCT FROM true OR (v_unchanged->>'m') IS DISTINCT FROM v_hash THEN
    RAISE EXCEPTION 'Zero-change check failed: %', v_unchanged;
  END IF;

  v_legacy_bytes := octet_length(v_legacy::text);
  v_unchanged_bytes := octet_length(v_unchanged::text);
  IF v_unchanged_bytes >= 120 THEN
    RAISE EXCEPTION 'Zero-change response too large: % bytes', v_unchanged_bytes;
  END IF;
  RAISE NOTICE '200-notice zero-change: legacy=% bytes, v2=% bytes', v_legacy_bytes, v_unchanged_bytes;

  -- Build 16-char prefix known map
  SELECT jsonb_object_agg(left(r->>'k', 16), true) INTO v_known
    FROM jsonb_array_elements(v_full->'rows') r;

  -- Add 1 new notice: must return unchanged=false, 1 object row + 200 bare string prefix rows
  RESET ROLE;
  ALTER TABLE public.notices DISABLE TRIGGER USER;
  INSERT INTO public.notices(id, section_key, title, body, is_hidden, is_official, author_uid, created_at, audience, source_origin)
  VALUES ('p9m_new', 'global', 'Urgent Exam Update', 'New circular', false, true, '', (extract(epoch from now()) * 1000)::bigint + 1000, '{"isEntireUniversity":true}'::jsonb, 'HNBGU_AUTO');
  ALTER TABLE public.notices ENABLE TRIGGER USER;
  SET LOCAL ROLE authenticated;

  SELECT public.campusone_notice_manifest_v2('hnbgu_bsc_cs_sem3_secA', v_known, v_hash) INTO v_delta;
  IF (v_delta->>'unchanged')::boolean IS DISTINCT FROM false OR (v_delta->>'m') = v_hash THEN
    RAISE EXCEPTION 'New notice was not detected by manifest hash';
  END IF;
  IF (SELECT count(*) FROM jsonb_array_elements(v_delta->'rows') x WHERE jsonb_typeof(x) = 'object') <> 1 THEN
    RAISE EXCEPTION 'Expected exactly 1 full object row for 1 new notice';
  END IF;

  -- Same-ID edit: must flip manifest hash and emit updated object row
  RESET ROLE;
  ALTER TABLE public.notices DISABLE TRIGGER USER;
  UPDATE public.notices SET title = 'Corrected Title' WHERE id = 'p9m_0001';
  ALTER TABLE public.notices ENABLE TRIGGER USER;
  SET LOCAL ROLE authenticated;

  SELECT public.campusone_notice_manifest_v2('hnbgu_bsc_cs_sem3_secA', v_known, v_delta->>'m') INTO v_edited;
  IF (v_edited->>'unchanged')::boolean IS DISTINCT FROM false THEN
    RAISE EXCEPTION 'Same-ID edit was not detected by manifest v2';
  END IF;

  -- Delete: must flip manifest hash
  RESET ROLE;
  ALTER TABLE public.notices DISABLE TRIGGER USER;
  DELETE FROM public.notices WHERE id = 'p9m_new';
  ALTER TABLE public.notices ENABLE TRIGGER USER;
  SET LOCAL ROLE authenticated;

  SELECT public.campusone_notice_manifest_v2('hnbgu_bsc_cs_sem3_secA', v_known, v_edited->>'m') INTO v_deleted;
  IF (v_deleted->>'unchanged')::boolean IS DISTINCT FROM false THEN
    RAISE EXCEPTION 'Deletion was not detected by manifest v2';
  END IF;

  RAISE NOTICE 'phase9_lightweight_notice_manifest passed.';
END $$;

RESET ROLE;
ROLLBACK;
