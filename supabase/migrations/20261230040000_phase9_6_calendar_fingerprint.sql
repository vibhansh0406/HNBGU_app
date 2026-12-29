-- ============================================================================
-- CampusOne Phase 9.6 — Academic Calendar Fingerprint Extension
--
-- Adds 'academic_calendar' to public.campusone_sync_fingerprint() without
-- changing its existing SECURITY INVOKER/DEFINER mode or per-table predicates
-- (works identically on both historical fresh CI replay and hosted upgraded
-- databases running 20261225180000).
--
-- Effect:
--   - Authenticated clients skip redundant 6h academic_calendar_events downloads
--     when unchanged (0 extra requests; rides inside existing fingerprint RPC).
--   - Important academic calendar updates flip the digest immediately so the
--     next sync downloads the updated schedule without waiting 6 hours.
--   - Old APKs ignore the extra JSON key safely (backward compatible).
--
-- Transaction-compatible (no BEGIN/COMMIT), idempotent.
-- ============================================================================

CREATE OR REPLACE FUNCTION public.campusone_academic_calendar_fingerprint()
RETURNS text
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $fn$
  SELECT CASE
    WHEN count(*) = 0 THEN 'empty'
    ELSE md5(
      count(*)::text
      || ':' || coalesce(sum(t.updated_at), 0)::text
      || ':' || coalesce(max(t.updated_at), 0)::text
      || ':' || coalesce(max(t.event_date)::text, '')
      || ':' || coalesce(string_agg(t.id::text || ':' || t.event_date::text || ':' || t.title || ':' || t.event_type, '|' ORDER BY t.id), '')
    )
  END
  FROM public.academic_calendar_events t;
$fn$;

REVOKE ALL ON FUNCTION public.campusone_academic_calendar_fingerprint() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.campusone_academic_calendar_fingerprint() TO authenticated, service_role;

DO $mig$
DECLARE
  v_def text;
  v_new text;
BEGIN
  SELECT pg_catalog.pg_get_functiondef(p.oid)
    INTO v_def
    FROM pg_catalog.pg_proc p
    JOIN pg_catalog.pg_namespace n ON n.oid = p.pronamespace
   WHERE n.nspname = 'public'
     AND p.proname = 'campusone_sync_fingerprint'
     AND pg_catalog.pg_get_function_identity_arguments(p.oid) = 'p_section_key text, p_college_id text';

  IF v_def IS NULL THEN
    RAISE EXCEPTION 'campusone_sync_fingerprint(text, text) not found';
  END IF;

  IF position('academic_calendar' in v_def) > 0 THEN
    RETURN;
  END IF;

  IF position('campusone_deleted_content_fingerprint(p_section_key, p_college_id)' in v_def) = 0 THEN
    RAISE EXCEPTION 'Unexpected campusone_sync_fingerprint definition; refusing blind rewrite';
  END IF;

  v_new := replace(
    v_def,
    'public.campusone_deleted_content_fingerprint(p_section_key, p_college_id)',
    'public.campusone_deleted_content_fingerprint(p_section_key, p_college_id), ''academic_calendar'', public.campusone_academic_calendar_fingerprint()'
  );
  EXECUTE v_new;
END $mig$;

NOTIFY pgrst, 'reload schema';
