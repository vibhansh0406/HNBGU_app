-- Regression test for 20261230040000_phase9_6_calendar_fingerprint.sql
BEGIN;

DO $$
DECLARE
  v_fp1 jsonb;
  v_fp2 jsonb;
  v_fp3 jsonb;
  v_secdef boolean;
  v_cfg text[];
BEGIN
  SELECT prosecdef, proconfig INTO v_secdef, v_cfg
    FROM pg_catalog.pg_proc p
    JOIN pg_catalog.pg_namespace n ON n.oid = p.pronamespace
   WHERE n.nspname = 'public' AND p.proname = 'campusone_academic_calendar_fingerprint';

  IF v_secdef IS DISTINCT FROM true THEN
    RAISE EXCEPTION 'campusone_academic_calendar_fingerprint must be SECURITY DEFINER';
  END IF;
  IF NOT ('search_path=""' = ANY(coalesce(v_cfg, ARRAY[]::text[])))
     AND NOT ('search_path=' = ANY(coalesce(v_cfg, ARRAY[]::text[]))) THEN
    RAISE EXCEPTION 'campusone_academic_calendar_fingerprint must pin search_path='''', got: %', v_cfg;
  END IF;
  IF has_function_privilege('anon', 'public.campusone_academic_calendar_fingerprint()', 'EXECUTE') THEN
    RAISE EXCEPTION 'anon must not execute campusone_academic_calendar_fingerprint()';
  END IF;
  IF NOT has_function_privilege('authenticated', 'public.campusone_academic_calendar_fingerprint()', 'EXECUTE') THEN
    RAISE EXCEPTION 'authenticated must execute campusone_academic_calendar_fingerprint()';
  END IF;

  v_fp1 := public.campusone_sync_fingerprint('hnbgu_bsc_cs_sem3_secA', 'hnbgu');
  IF NOT (v_fp1 ? 'notices' AND v_fp1 ? 'deleted_content' AND v_fp1 ? 'academic_calendar') THEN
    RAISE EXCEPTION 'campusone_sync_fingerprint missing expected keys: %', v_fp1;
  END IF;

  INSERT INTO public.academic_calendar_events(
    source_key, source_document_key, title, description, event_date, event_type,
    audience, source_url, is_official, updated_at
  ) VALUES (
    'p96_cal_1', 'p96_doc_1', 'Mid Sem Exam Start', 'Sample', DATE '2026-10-12', 'EXAM',
    '{"isEntireUniversity":true}'::jsonb, 'https://hnbgu.ac.in/test', true, 1760000000000
  );

  v_fp2 := public.campusone_sync_fingerprint('hnbgu_bsc_cs_sem3_secA', 'hnbgu');
  IF v_fp2->>'academic_calendar' IS NOT DISTINCT FROM v_fp1->>'academic_calendar' THEN
    RAISE EXCEPTION 'academic_calendar fingerprint did not change on insert';
  END IF;
  IF v_fp2->>'notices' IS DISTINCT FROM v_fp1->>'notices' THEN
    RAISE EXCEPTION 'notices fingerprint changed unexpectedly on calendar insert';
  END IF;

  UPDATE public.academic_calendar_events
     SET event_date = DATE '2026-10-15'
   WHERE source_key = 'p96_cal_1';

  v_fp3 := public.campusone_sync_fingerprint('hnbgu_bsc_cs_sem3_secA', 'hnbgu');
  IF v_fp3->>'academic_calendar' IS NOT DISTINCT FROM v_fp2->>'academic_calendar' THEN
    RAISE EXCEPTION 'academic_calendar fingerprint did not change on date revision without updated_at bump';
  END IF;

  RAISE NOTICE 'phase9_6_calendar_fingerprint passed.';
END $$;

ROLLBACK;
