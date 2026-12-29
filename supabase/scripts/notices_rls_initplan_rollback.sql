-- ============================================================================
-- Rollback script for 20261230000000_phase9_notices_rls_initplan.sql
--
-- IMPORTANT: Before applying Task 1 in staging/production, capture the exact
-- live definitions from pg_policies so any hosted-only branch (such as
-- notices_approved_moderator_global_auto_select) can be restored verbatim:
--
--   SELECT policyname, permissive, roles, cmd, qual, with_check
--     FROM pg_catalog.pg_policies
--    WHERE schemaname = 'public' AND tablename = 'notices'
--    ORDER BY policyname;
--
-- This script restores the repository's pre-Task-1 policy definitions
-- (20261216060431 + 20261218015954 + 20261218022912 + 20261221193653) and
-- drops campusone_notice_reader_context(). On consolidated hosted databases,
-- re-apply the captured notices_select_unified qual verbatim instead of
-- recreating notices_select_scoped.
-- It deliberately does NOT restore legacy blanket policies
-- (campusone_read_notices, notices_select, campusone_staff_write_notices).
-- ============================================================================

CREATE OR REPLACE FUNCTION public.campusone_notice_author_college(p_author_uid text, p_posted_by uuid)
RETURNS text
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = pg_catalog, public
AS $fn$
  SELECT p.college_id
    FROM public.profiles p
   WHERE p.id = coalesce(
     CASE
       WHEN p_author_uid ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
       THEN p_author_uid::uuid
       ELSE NULL
     END,
     p_posted_by
   )
   LIMIT 1;
$fn$;

REVOKE ALL ON FUNCTION public.campusone_notice_author_college(text, uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.campusone_notice_author_college(text, uuid) TO authenticated, service_role;

DROP POLICY IF EXISTS notices_hold_visibility ON public.notices;
CREATE POLICY notices_hold_visibility ON public.notices
  AS RESTRICTIVE
  FOR SELECT
  TO authenticated
  USING (
    NOT is_hidden
    OR (SELECT public.campusone_is_owner())
    OR (
      (SELECT public.campusone_caller_role()) = 'ADMIN'
      AND (SELECT public.campusone_has_permission('MODERATE_REPORTS'))
      AND EXISTS (
        SELECT 1 FROM public.profiles
         WHERE id = (SELECT auth.uid())
           AND role = 'ADMIN'
           AND NOT coalesce(is_suspended, false)
      )
    )
    OR EXISTS (
      SELECT 1 FROM public.profiles
       WHERE id = (SELECT auth.uid())
         AND role = 'MODERATOR'
         AND is_moderator_approved IS TRUE
         AND NOT coalesce(is_suspended, false)
    )
  );

DROP POLICY IF EXISTS notices_audience_target_visibility ON public.notices;
CREATE POLICY notices_audience_target_visibility ON public.notices
  AS RESTRICTIVE
  FOR SELECT
  TO authenticated
  USING (
    EXISTS (
      SELECT 1 FROM public.profiles p
       WHERE p.id = (SELECT auth.uid())
         AND (
           p.role <> 'STUDENT'
           OR NOT (
             notices.audience ?| array[
               'isEntireUniversity', 'allCampuses', 'campuses',
               'allCourses', 'courseIds', 'allSemesters', 'semesters',
               'allSections', 'sections'
             ]
           )
           OR coalesce((notices.audience ->> 'isEntireUniversity')::boolean, false)
           OR (
             (coalesce((notices.audience ->> 'allCampuses')::boolean, false)
               OR (coalesce(notices.audience -> 'campuses', '[]'::jsonb) ? p.college_name))
             AND (coalesce((notices.audience ->> 'allCourses')::boolean, false)
               OR (coalesce(notices.audience -> 'courseIds', '[]'::jsonb) ? p.course_id))
             AND (coalesce((notices.audience ->> 'allSemesters')::boolean, false)
               OR EXISTS (
                 SELECT 1
                 FROM jsonb_array_elements_text(coalesce(notices.audience -> 'semesters', '[]'::jsonb)) AS sv(value)
                 WHERE sv.value = p.semester::text
               ))
             AND (coalesce((notices.audience ->> 'allSections')::boolean, false)
               OR (coalesce(notices.audience -> 'sections', '[]'::jsonb) ? upper(p.section)))
           )
         )
    )
  );

DO $rb$
BEGIN
  IF EXISTS (
    SELECT 1 FROM pg_catalog.pg_policies
    WHERE schemaname = 'public' AND tablename = 'notices' AND policyname = 'notices_select_scoped'
  ) THEN
    EXECUTE 'DROP POLICY notices_select_scoped ON public.notices';
    EXECUTE $pol$
      CREATE POLICY notices_select_scoped ON public.notices
      FOR SELECT TO authenticated
      USING (
        EXISTS (
          SELECT 1
            FROM public.profiles p
           WHERE p.id = (SELECT auth.uid())
             AND (
               (p.role = 'STUDENT' AND notices.source_origin = 'HNBGU_AUTO' AND notices.section_key = 'global')
               OR public.campusone_notice_author_college(notices.author_uid, notices.posted_by) = p.college_id
             )
             AND (
               p.role IN ('ADMIN', 'SUPER_ADMIN', 'MODERATOR')
               OR (p.role = 'CR' AND (notices.section_key = 'global' OR notices.section_key = p.college_id || '_' || p.course_id || '_sem' || p.semester || '_sec' || p.section))
               OR (
                 p.role = 'STUDENT'
                 AND (notices.section_key = 'global' OR notices.section_key = p.college_id || '_' || p.course_id || '_sem' || p.semester || '_sec' || p.section)
                 AND (coalesce(jsonb_array_length(notices.audience -> 'courses'), 0) = 0 OR (notices.audience -> 'courses') ? p.course_id)
                 AND (coalesce(jsonb_array_length(notices.audience -> 'semesters'), 0) = 0 OR (notices.audience -> 'semesters') ? p.semester::text)
                 AND (coalesce(jsonb_array_length(notices.audience -> 'years'), 0) = 0 OR (notices.audience -> 'years') ? (((p.semester + 1) / 2)::text))
                 AND (coalesce(jsonb_array_length(notices.audience -> 'sections'), 0) = 0 OR (notices.audience -> 'sections') ? upper(p.section))
                 AND (
                   coalesce(jsonb_array_length(notices.audience -> 'subjects'), 0) = 0
                   OR EXISTS (
                     SELECT 1
                       FROM public.subjects s
                      WHERE s.id IN (SELECT jsonb_array_elements_text(notices.audience -> 'subjects'))
                        AND s.section_key = p.college_id || '_' || p.course_id || '_sem' || p.semester || '_sec' || p.section
                   )
                 )
               )
             )
        )
      )
    $pol$;
  END IF;

  IF EXISTS (
    SELECT 1 FROM pg_catalog.pg_policies
    WHERE schemaname = 'public' AND tablename = 'notices' AND policyname = 'notices_moderator_manage'
  ) THEN
    EXECUTE $pol$
      ALTER POLICY notices_moderator_manage ON public.notices
      USING (
        (SELECT public.campusone_caller_role()) = 'MODERATOR'
        AND is_official = false
        AND EXISTS (
          SELECT 1 FROM public.profiles p
           WHERE p.id = (SELECT auth.uid())
             AND (notices.section_key = 'global' OR left(notices.section_key, length(p.college_id) + 1) = p.college_id || '_')
        )
      )
    $pol$;
  END IF;
END
$rb$;

-- Drop helper only if no remaining policy depends on it (e.g. if notices_select_unified
-- still needs manual restore from pre-change pg_policies snapshot).
DO $drop$
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM pg_catalog.pg_policies
    WHERE schemaname = 'public' AND tablename = 'notices'
      AND qual LIKE '%campusone_notice_reader_context%'
  ) THEN
    DROP FUNCTION IF EXISTS public.campusone_notice_reader_context();
  ELSE
    RAISE NOTICE 'Retaining campusone_notice_reader_context() because a notices policy still references it; restore notices_select_unified from pre-change snapshot first.';
  END IF;
END
$drop$;

NOTIFY pgrst, 'reload schema';
