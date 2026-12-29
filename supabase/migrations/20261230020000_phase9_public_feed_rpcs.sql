-- ============================================================================
-- CampusOne Phase 9 Task 3 — Hardened Public-Feed RPCs for Edge Cache Worker
--
-- Root cause of HTTP 502:
--   workers/campusone-public-cache called /rest/v1/notices and
--   /rest/v1/academic_calendar_events using SUPABASE_ANON_KEY. Both tables
--   revoke anon privileges and enforce RLS strictly TO authenticated, so
--   PostgREST returned HTTP 401/403 and the Worker surfaced HTTP 502.
--
-- Fix (zero anonymous table access, zero service_role exposure):
--   - Add strictly filtered, read-only, column-allowlisted SECURITY DEFINER
--     RPCs with SET search_path = '' and explicit execution grants:
--       public.campusone_public_notices(p_limit integer DEFAULT 100)
--       public.campusone_public_academic_calendar(p_limit integer DEFAULT 200)
--   - Explicitly revoke anon access on public.notices and
--     public.academic_calendar_events (defense in depth).
--   - Add private helper campusone_is_entire_university_audience(jsonb)
--     (revoked from PUBLIC/anon/authenticated) rejecting non-boolean flags
--     and any non-empty or malformed narrowing selector array.
--   - Exclude all internal/PII columns (author_uid, posted_by, author_role,
--     source_hash, source_key on notices, notify_students, is_read, etc.).
--   - Cast id::text so functions work identically on both UUID (hosted) and
--     text (historical CI snapshot) notices.id schemas.
--
-- Transaction-compatible (no BEGIN/COMMIT), idempotent.
-- ============================================================================

-- Defense in depth: ensure anon never holds direct table access.
REVOKE ALL ON TABLE public.notices FROM anon;
REVOKE ALL ON TABLE public.academic_calendar_events FROM anon;

-- Strict fail-closed audience check: requires JSON object with boolean
-- isEntireUniversity = true and no populated or malformed narrowing arrays.
CREATE OR REPLACE FUNCTION public.campusone_is_entire_university_audience(p_audience jsonb)
RETURNS boolean
LANGUAGE sql
IMMUTABLE
SET search_path = ''
AS $fn$
  SELECT
    p_audience IS NOT NULL
    AND jsonb_typeof(p_audience) = 'object'
    AND jsonb_typeof(p_audience -> 'isEntireUniversity') = 'boolean'
    AND (p_audience -> 'isEntireUniversity') = 'true'::jsonb
    AND (
      p_audience -> 'campuses' IS NULL
      OR (jsonb_typeof(p_audience -> 'campuses') = 'array' AND jsonb_array_length(p_audience -> 'campuses') = 0)
    )
    AND (
      p_audience -> 'courseIds' IS NULL
      OR (jsonb_typeof(p_audience -> 'courseIds') = 'array' AND jsonb_array_length(p_audience -> 'courseIds') = 0)
    )
    AND (
      p_audience -> 'semesters' IS NULL
      OR (jsonb_typeof(p_audience -> 'semesters') = 'array' AND jsonb_array_length(p_audience -> 'semesters') = 0)
    )
    AND (
      p_audience -> 'sections' IS NULL
      OR (jsonb_typeof(p_audience -> 'sections') = 'array' AND jsonb_array_length(p_audience -> 'sections') = 0)
    )
    AND (
      p_audience -> 'courses' IS NULL
      OR (jsonb_typeof(p_audience -> 'courses') = 'array' AND jsonb_array_length(p_audience -> 'courses') = 0)
    )
    AND (
      p_audience -> 'years' IS NULL
      OR (jsonb_typeof(p_audience -> 'years') = 'array' AND jsonb_array_length(p_audience -> 'years') = 0)
    )
    AND (
      p_audience -> 'subjects' IS NULL
      OR (jsonb_typeof(p_audience -> 'subjects') = 'array' AND jsonb_array_length(p_audience -> 'subjects') = 0)
    );
$fn$;

REVOKE ALL ON FUNCTION public.campusone_is_entire_university_audience(jsonb) FROM PUBLIC, anon, authenticated;

-- Small partial indexes for fast public-feed reads without bloating write paths.
CREATE INDEX IF NOT EXISTS notices_public_auto_created_idx
  ON public.notices (created_at DESC, id)
  WHERE section_key = 'global'
    AND source_origin = 'HNBGU_AUTO'
    AND is_hidden = false
    AND is_official = true;

CREATE INDEX IF NOT EXISTS academic_calendar_public_date_idx
  ON public.academic_calendar_events (event_date ASC, id)
  WHERE is_official = true;

-- Public-only official university notices RPC (explicit column allowlist).
CREATE OR REPLACE FUNCTION public.campusone_public_notices(p_limit integer DEFAULT 100)
RETURNS TABLE (
  id text,
  section_key text,
  title text,
  body text,
  attachment_url text,
  attachment_type text,
  is_pinned boolean,
  is_hidden boolean,
  category text,
  priority text,
  is_official boolean,
  author_name text,
  created_at bigint,
  source_url text,
  source_origin text,
  audience jsonb
)
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $fn$
  SELECT
    n.id::text,
    n.section_key,
    n.title,
    n.body,
    n.attachment_url,
    n.attachment_type,
    n.is_pinned,
    false AS is_hidden,
    n.category,
    n.priority,
    n.is_official,
    n.author_name,
    n.created_at,
    n.source_url,
    n.source_origin,
    '{"isEntireUniversity":true}'::jsonb AS audience
  FROM public.notices n
  WHERE n.section_key = 'global'
    AND n.source_origin = 'HNBGU_AUTO'
    AND n.is_hidden IS FALSE
    AND n.is_official IS TRUE
    AND public.campusone_is_entire_university_audience(n.audience)
    AND n.created_at >= (extract(epoch from now()) * 1000)::bigint - 31536000000
  ORDER BY n.created_at DESC, n.id ASC
  LIMIT least(greatest(coalesce(p_limit, 100), 1), 100);
$fn$;

REVOKE ALL ON FUNCTION public.campusone_public_notices(integer) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.campusone_public_notices(integer) TO anon, authenticated, service_role;

-- Public-only official university-wide academic calendar RPC (explicit column allowlist).
CREATE OR REPLACE FUNCTION public.campusone_public_academic_calendar(p_limit integer DEFAULT 200)
RETURNS TABLE (
  id text,
  source_key text,
  source_document_key text,
  title text,
  description text,
  event_date date,
  event_type text,
  course_code text,
  course_name text,
  semester integer,
  audience jsonb,
  source_url text,
  source_page_url text,
  confidence numeric,
  is_official boolean,
  updated_at bigint
)
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $fn$
  SELECT
    c.id::text,
    c.source_key,
    c.source_document_key,
    c.title,
    c.description,
    c.event_date,
    c.event_type,
    c.course_code,
    c.course_name,
    c.semester,
    '{"isEntireUniversity":true}'::jsonb AS audience,
    c.source_url,
    c.source_page_url,
    c.confidence,
    c.is_official,
    c.updated_at
  FROM public.academic_calendar_events c
  WHERE c.is_official IS TRUE
    AND coalesce(c.course_code, '') = ''
    AND c.semester IS NULL
    AND public.campusone_is_entire_university_audience(c.audience)
  ORDER BY c.event_date ASC, c.id ASC
  LIMIT least(greatest(coalesce(p_limit, 200), 1), 200);
$fn$;

REVOKE ALL ON FUNCTION public.campusone_public_academic_calendar(integer) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.campusone_public_academic_calendar(integer) TO anon, authenticated, service_role;

NOTIFY pgrst, 'reload schema';
