-- ============================================================================
-- CampusOne Phase 9 Task 1 — Notices RLS InitPlan Optimization
--
-- Root cause:
--   1. notices_audience_target_visibility and notices_select_scoped (or
--      notices_select_unified after 20261222101500/20261225160000) ran
--      correlated EXISTS (SELECT 1 FROM public.profiles p WHERE p.id = ...)
--      subqueries per candidate notice row because the subquery also referenced
--      notices.audience / notices.section_key / notices.author_uid.
--   2. notices_moderator_manage ran a separate correlated profiles lookup per
--      row for moderators.
--   3. campusone_caller_role() ran as SECURITY INVOKER under profiles RLS,
--      inflating InitPlan buffer hits, and high estimated plan costs (>100k)
--      triggered PostgreSQL JIT compilation (~68-76 ms on 10k notices locally).
--   4. notices_select_scoped invoked campusone_notice_author_college() before
--      cheap role, section_key, and audience filters.
--
-- Fix:
--   - Add STABLE SECURITY DEFINER helper public.campusone_notice_reader_context()
--     (search_path = '', PUBLIC/anon revoked) returning only the caller's own
--     profile authorization fields.
--   - Consume it via ONE (WITH ctx AS MATERIALIZED (SELECT ... ) SELECT ... FROM ctx)
--     per policy so PostgreSQL 15 evaluates it once (loops=1) instead of once
--     per sublink or once per row.
--   - Short-circuit cheap owner/ADMIN/MODERATOR/section_key/audience/HNBGU_AUTO
--     predicates before calling campusone_notice_author_college().
--   - Preserve exact authorization semantics across all roles, including
--     fail-closed behavior when a profile row is missing.
--   - Preserve any unrecognized top-level OR branch in notices_select_unified
--     (such as hosted notices_approved_moderator_global_auto_select) verbatim.
--   - Guard campusone_notice_author_college() against running regex on empty strings.
--
-- Safe, additive, transaction-compatible (no BEGIN/COMMIT), idempotent.
-- No table schema changes or data backfills required.
-- ============================================================================

CREATE OR REPLACE FUNCTION public.campusone_notice_reader_context()
RETURNS jsonb
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $fn$
  WITH req AS (
    SELECT
      auth.uid() AS uid,
      (
        auth.role() = 'service_role'
        OR auth.uid() = 'b2b52ade-0fcc-4e1d-9c39-ca284789c960'::uuid
      ) AS is_owner
  )
  SELECT coalesce(
    (
      SELECT jsonb_build_object(
        'missing', false,
        'role', p.role,
        'college_id', p.college_id,
        'college_name', p.college_name,
        'course_id', p.course_id,
        'semester_text', p.semester::text,
        'year_text', (((p.semester + 1) / 2)::text),
        'section_upper', upper(p.section),
        'section_key', p.college_id || '_' || p.course_id || '_sem' || p.semester || '_sec' || p.section,
        'college_prefix', p.college_id || '_',
        'college_prefix_len', length(p.college_id) + 1,
        'is_moderator_approved', (p.is_moderator_approved IS TRUE),
        'is_suspended', coalesce(p.is_suspended, false),
        'is_owner', req.is_owner,
        'can_moderate_reports', (
          req.is_owner
          OR (
            p.role = 'ADMIN'
            AND EXISTS (
              SELECT 1
              FROM public.role_permissions rp
              WHERE rp.role = p.role
                AND rp.permission = 'MODERATE_REPORTS'
            )
          )
        )
      )
      FROM req
      JOIN public.profiles p ON p.id = req.uid
      LIMIT 1
    ),
    jsonb_build_object(
      'missing', true,
      'is_owner', (SELECT is_owner FROM req)
    )
  );
$fn$;

REVOKE ALL ON FUNCTION public.campusone_notice_reader_context() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.campusone_notice_reader_context() TO authenticated, service_role;

-- Short-circuit regex evaluation when author_uid is NULL or empty.
CREATE OR REPLACE FUNCTION public.campusone_notice_author_college(p_author_uid text, p_posted_by uuid)
RETURNS text
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $fn$
  SELECT p.college_id
    FROM public.profiles p
   WHERE p.id = coalesce(
     CASE
       WHEN p_author_uid IS NOT NULL
         AND p_author_uid <> ''
         AND p_author_uid ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
       THEN p_author_uid::uuid
       ELSE NULL
     END,
     p_posted_by
   )
   LIMIT 1;
$fn$;

REVOKE ALL ON FUNCTION public.campusone_notice_author_college(text, uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.campusone_notice_author_college(text, uuid) TO authenticated, service_role;

-- Remove legacy blanket permissive policies if still present:
--   - campusone_read_notices (schema.sql:1128, USING true for public) and
--     notices_select (schema.sql:1875, USING true for authenticated) were
--     dropped by 20261123195042 (skipped by historical baseline CI replay).
--   - campusone_staff_write_notices (schema.sql:2239, FOR ALL USING
--     campusone_is_staff()) was never dropped by any subsequent migration and
--     allows active CRs and unapproved moderators to bypass read/write scoping
--     on all non-hidden notices.
DROP POLICY IF EXISTS campusone_read_notices ON public.notices;
DROP POLICY IF EXISTS notices_select ON public.notices;
DROP POLICY IF EXISTS campusone_staff_write_notices ON public.notices;

-- Restrictive policy: hidden notices visible only to owner, active ADMIN with
-- MODERATE_REPORTS, or active approved MODERATOR.
DROP POLICY IF EXISTS notices_hold_visibility ON public.notices;
CREATE POLICY notices_hold_visibility ON public.notices
  AS RESTRICTIVE
  FOR SELECT
  TO authenticated
  USING (
    NOT is_hidden
    OR (
      WITH ctx AS MATERIALIZED (
        SELECT public.campusone_notice_reader_context() AS c
      )
      SELECT
        coalesce((c ->> 'is_owner')::boolean, false)
        OR (
          NOT coalesce((c ->> 'missing')::boolean, true)
          AND NOT coalesce((c ->> 'is_suspended')::boolean, true)
          AND (
            ((c ->> 'role') = 'ADMIN' AND coalesce((c ->> 'can_moderate_reports')::boolean, false))
            OR ((c ->> 'role') = 'MODERATOR' AND coalesce((c ->> 'is_moderator_approved')::boolean, false))
          )
        )
      FROM ctx
    )
  );

-- Restrictive policy: enforce AudienceTarget JSON for STUDENT role with a
-- single materialized reader context per query.
DROP POLICY IF EXISTS notices_audience_target_visibility ON public.notices;
CREATE POLICY notices_audience_target_visibility ON public.notices
  AS RESTRICTIVE
  FOR SELECT
  TO authenticated
  USING (
    (
      WITH ctx AS MATERIALIZED (
        SELECT public.campusone_notice_reader_context() AS c
      )
      SELECT
        CASE
          WHEN coalesce((c ->> 'missing')::boolean, true) THEN false
          WHEN (c ->> 'role') <> 'STUDENT' THEN true
          WHEN NOT (
            notices.audience ?| array[
              'isEntireUniversity', 'allCampuses', 'campuses',
              'allCourses', 'courseIds', 'allSemesters', 'semesters',
              'allSections', 'sections'
            ]
          ) THEN true
          WHEN coalesce((notices.audience ->> 'isEntireUniversity')::boolean, false) THEN true
          ELSE
            (coalesce((notices.audience ->> 'allCampuses')::boolean, false)
              OR (coalesce(notices.audience -> 'campuses', '[]'::jsonb) ? (c ->> 'college_name')))
            AND (coalesce((notices.audience ->> 'allCourses')::boolean, false)
              OR (coalesce(notices.audience -> 'courseIds', '[]'::jsonb) ? (c ->> 'course_id')))
            AND (coalesce((notices.audience ->> 'allSemesters')::boolean, false)
              OR EXISTS (
                SELECT 1
                FROM jsonb_array_elements_text(coalesce(notices.audience -> 'semesters', '[]'::jsonb)) AS sv(value)
                WHERE sv.value = (c ->> 'semester_text')
              ))
            AND (coalesce((notices.audience ->> 'allSections')::boolean, false)
              OR (coalesce(notices.audience -> 'sections', '[]'::jsonb) ? (c ->> 'section_upper')))
        END
      FROM ctx
    )
  );

-- Apply InitPlan optimization to permissive SELECT policy in both hosted
-- (consolidated notices_select_unified) and unconsolidated (CI replay) states,
-- preserving any unrecognized hosted top-level OR branch verbatim.
DO $migration$
DECLARE
  v_qual text;
  v_extra_branches text[] := ARRAY[]::text[];
  v_queue text[];
  v_cur text;
  v_len int;
  v_i int;
  v_ch text;
  v_depth int;
  v_in_str boolean;
  v_start int;
  v_parts text[];
  v_part text;
  v_all_wrapped boolean;
  v_scoped_case text;
  v_unified_case text;
  v_extra_sql text := '';
  v_has_unified boolean;
BEGIN
  v_scoped_case := $sql$
    (
      WITH ctx AS MATERIALIZED (
        SELECT public.campusone_notice_reader_context() AS c
      )
      SELECT
        CASE
          WHEN coalesce((c ->> 'missing')::boolean, true)
          THEN false
          WHEN (c ->> 'role') IN ('ADMIN', 'SUPER_ADMIN', 'MODERATOR')
          THEN (
            public.campusone_notice_author_college(notices.author_uid, notices.posted_by)
            = (c ->> 'college_id')
          )
          WHEN (c ->> 'role') = 'CR'
          THEN (
            (notices.section_key = 'global' OR notices.section_key = (c ->> 'section_key'))
            AND public.campusone_notice_author_college(notices.author_uid, notices.posted_by)
                = (c ->> 'college_id')
          )
          WHEN (c ->> 'role') = 'STUDENT'
          THEN (
            (notices.section_key = 'global' OR notices.section_key = (c ->> 'section_key'))
            AND (coalesce(jsonb_array_length(notices.audience -> 'courses'), 0) = 0
              OR (notices.audience -> 'courses') ? (c ->> 'course_id'))
            AND (coalesce(jsonb_array_length(notices.audience -> 'semesters'), 0) = 0
              OR (notices.audience -> 'semesters') ? (c ->> 'semester_text'))
            AND (coalesce(jsonb_array_length(notices.audience -> 'years'), 0) = 0
              OR (notices.audience -> 'years') ? (c ->> 'year_text'))
            AND (coalesce(jsonb_array_length(notices.audience -> 'sections'), 0) = 0
              OR (notices.audience -> 'sections') ? (c ->> 'section_upper'))
            AND (
              coalesce(jsonb_array_length(notices.audience -> 'subjects'), 0) = 0
              OR EXISTS (
                SELECT 1
                FROM public.subjects s
                WHERE s.id IN (SELECT jsonb_array_elements_text(notices.audience -> 'subjects'))
                  AND s.section_key = (c ->> 'section_key')
              )
            )
            AND (
              (notices.source_origin = 'HNBGU_AUTO' AND notices.section_key = 'global')
              OR public.campusone_notice_author_college(notices.author_uid, notices.posted_by)
                 = (c ->> 'college_id')
            )
          )
          ELSE false
        END
      FROM ctx
    )
  $sql$;

  v_unified_case := $sql$
    (
      WITH ctx AS MATERIALIZED (
        SELECT public.campusone_notice_reader_context() AS c
      )
      SELECT
        CASE
          WHEN coalesce((c ->> 'is_owner')::boolean, false)
            OR (c ->> 'role') = 'ADMIN'
          THEN true
          WHEN coalesce((c ->> 'missing')::boolean, true)
          THEN false
          WHEN (c ->> 'role') = 'MODERATOR'
          THEN (
            (
              NOT notices.is_official
              AND (
                notices.section_key = 'global'
                OR left(notices.section_key, (c ->> 'college_prefix_len')::integer) = (c ->> 'college_prefix')
              )
            )
            OR public.campusone_notice_author_college(notices.author_uid, notices.posted_by)
               = (c ->> 'college_id')
          )
          WHEN (c ->> 'role') = 'SUPER_ADMIN'
          THEN (
            public.campusone_notice_author_college(notices.author_uid, notices.posted_by)
            = (c ->> 'college_id')
          )
          WHEN (c ->> 'role') = 'CR'
          THEN (
            (notices.section_key = 'global' OR notices.section_key = (c ->> 'section_key'))
            AND public.campusone_notice_author_college(notices.author_uid, notices.posted_by)
                = (c ->> 'college_id')
          )
          WHEN (c ->> 'role') = 'STUDENT'
          THEN (
            (notices.section_key = 'global' OR notices.section_key = (c ->> 'section_key'))
            AND (coalesce(jsonb_array_length(notices.audience -> 'courses'), 0) = 0
              OR (notices.audience -> 'courses') ? (c ->> 'course_id'))
            AND (coalesce(jsonb_array_length(notices.audience -> 'semesters'), 0) = 0
              OR (notices.audience -> 'semesters') ? (c ->> 'semester_text'))
            AND (coalesce(jsonb_array_length(notices.audience -> 'years'), 0) = 0
              OR (notices.audience -> 'years') ? (c ->> 'year_text'))
            AND (coalesce(jsonb_array_length(notices.audience -> 'sections'), 0) = 0
              OR (notices.audience -> 'sections') ? (c ->> 'section_upper'))
            AND (
              coalesce(jsonb_array_length(notices.audience -> 'subjects'), 0) = 0
              OR EXISTS (
                SELECT 1
                FROM public.subjects s
                WHERE s.id IN (SELECT jsonb_array_elements_text(notices.audience -> 'subjects'))
                  AND s.section_key = (c ->> 'section_key')
              )
            )
            AND (
              (notices.source_origin = 'HNBGU_AUTO' AND notices.section_key = 'global')
              OR public.campusone_notice_author_college(notices.author_uid, notices.posted_by)
                 = (c ->> 'college_id')
            )
          )
          ELSE false
        END
      FROM ctx
    )
  $sql$;

  SELECT qual INTO v_qual
  FROM pg_catalog.pg_policies
  WHERE schemaname = 'public'
    AND tablename = 'notices'
    AND policyname = 'notices_select_unified'
    AND cmd = 'SELECT';

  v_has_unified := (v_qual IS NOT NULL);

  IF v_has_unified THEN
    -- Already migrated to InitPlan helper: skip rewriting unless a legacy branch remains.
    IF v_qual LIKE '%campusone_notice_reader_context%' AND v_qual NOT LIKE '%FROM profiles p%' AND v_qual NOT LIKE '%from public.profiles p%' THEN
      NULL;
    ELSE
      -- Recursively split top-level OR branches while respecting parentheses and SQL strings.
      v_queue := ARRAY[btrim(v_qual)];
      WHILE coalesce(array_length(v_queue, 1), 0) > 0 LOOP
        v_cur := btrim(v_queue[1]);
        v_queue := v_queue[2:];

        -- Strip redundant balanced outer parentheses
        LOOP
          v_len := length(v_cur);
          EXIT WHEN v_len < 2 OR substr(v_cur, 1, 1) <> '(' OR substr(v_cur, v_len, 1) <> ')';
          v_depth := 0;
          v_in_str := false;
          v_all_wrapped := true;
          v_i := 1;
          WHILE v_i <= v_len LOOP
            v_ch := substr(v_cur, v_i, 1);
            IF v_in_str THEN
              IF v_ch = '''' THEN
                IF v_i < v_len AND substr(v_cur, v_i + 1, 1) = '''' THEN
                  v_i := v_i + 1;
                ELSE
                  v_in_str := false;
                END IF;
              END IF;
            ELSIF v_ch = '''' THEN
              v_in_str := true;
            ELSIF v_ch = '(' THEN
              v_depth := v_depth + 1;
            ELSIF v_ch = ')' THEN
              v_depth := v_depth - 1;
              IF v_depth = 0 AND v_i < v_len THEN
                v_all_wrapped := false;
                EXIT;
              END IF;
            END IF;
            v_i := v_i + 1;
          END LOOP;
          EXIT WHEN NOT v_all_wrapped;
          v_cur := btrim(substr(v_cur, 2, v_len - 2));
        END LOOP;

        -- Split v_cur at depth-0 ' OR ' tokens (case-insensitive)
        v_parts := ARRAY[]::text[];
        v_depth := 0;
        v_in_str := false;
        v_start := 1;
        v_len := length(v_cur);
        v_i := 1;
        WHILE v_i <= v_len LOOP
          v_ch := substr(v_cur, v_i, 1);
          IF v_in_str THEN
            IF v_ch = '''' THEN
              IF v_i < v_len AND substr(v_cur, v_i + 1, 1) = '''' THEN
                v_i := v_i + 1;
              ELSE
                v_in_str := false;
              END IF;
            END IF;
          ELSIF v_ch = '''' THEN
            v_in_str := true;
          ELSIF v_ch = '(' THEN
            v_depth := v_depth + 1;
          ELSIF v_ch = ')' THEN
            v_depth := v_depth - 1;
          ELSIF v_depth = 0 AND upper(substr(v_cur, v_i, 4)) = ' OR ' THEN
            v_parts := array_append(v_parts, btrim(substr(v_cur, v_start, v_i - v_start)));
            v_start := v_i + 4;
            v_i := v_i + 3;
          END IF;
          v_i := v_i + 1;
        END LOOP;
        v_parts := array_append(v_parts, btrim(substr(v_cur, v_start)));

        IF array_length(v_parts, 1) > 1 THEN
          v_queue := v_parts || v_queue;
        ELSE
          v_part := v_parts[1];
          IF v_part = '' THEN
            NULL;
          ELSIF (v_part LIKE '%campusone_notice_author_college%' AND v_part NOT LIKE '%is_moderator_approved%')
             OR (v_part LIKE '%is_official%' AND v_part LIKE '%MODERATOR%' AND v_part NOT LIKE '%is_moderator_approved%')
             OR (v_part LIKE '%campusone_is_owner%' AND v_part NOT LIKE '%is_moderator_approved%' AND v_part NOT LIKE '%HNBGU_AUTO%')
             OR (v_part LIKE '%campusone_caller_role%' AND v_part LIKE '%''ADMIN''%' AND v_part NOT LIKE '%is_moderator_approved%' AND v_part NOT LIKE '%HNBGU_AUTO%')
          THEN
            -- Known branch superseded by v_unified_case.
            NULL;
          ELSE
            RAISE NOTICE 'Preserving unrecognized notices_select_unified branch verbatim: %', left(v_part, 160);
            v_extra_branches := array_append(v_extra_branches, '(' || v_part || ')');
          END IF;
        END IF;
      END LOOP;

      IF coalesce(array_length(v_extra_branches, 1), 0) > 0 THEN
        v_extra_sql := ' OR ' || array_to_string(v_extra_branches, ' OR ');
      END IF;

      EXECUTE 'DROP POLICY notices_select_unified ON public.notices';
      EXECUTE format(
        'CREATE POLICY notices_select_unified ON public.notices AS PERMISSIVE FOR SELECT TO authenticated USING (%s%s)',
        v_unified_case,
        v_extra_sql
      );
    END IF;
  ELSIF EXISTS (
    SELECT 1 FROM pg_catalog.pg_policies
    WHERE schemaname = 'public' AND tablename = 'notices' AND policyname = 'notices_select_scoped'
  ) THEN
    EXECUTE 'DROP POLICY notices_select_scoped ON public.notices';
    EXECUTE format(
      'CREATE POLICY notices_select_scoped ON public.notices AS PERMISSIVE FOR SELECT TO authenticated USING (%s)',
      v_scoped_case
    );
  END IF;

  -- If notices_moderator_manage still exists separately (unconsolidated state),
  -- optimize its USING clause while leaving its WITH CHECK clause intact.
  IF EXISTS (
    SELECT 1 FROM pg_catalog.pg_policies
    WHERE schemaname = 'public' AND tablename = 'notices' AND policyname = 'notices_moderator_manage'
  ) THEN
    EXECUTE $pol$
      ALTER POLICY notices_moderator_manage ON public.notices
        USING (
          (
            WITH ctx AS MATERIALIZED (
              SELECT public.campusone_notice_reader_context() AS c
            )
            SELECT
              NOT coalesce((c ->> 'missing')::boolean, true)
              AND (c ->> 'role') = 'MODERATOR'
              AND NOT notices.is_official
              AND (
                notices.section_key = 'global'
                OR left(notices.section_key, (c ->> 'college_prefix_len')::integer) = (c ->> 'college_prefix')
              )
            FROM ctx
          )
        )
    $pol$;
  END IF;
END
$migration$;


-- Historical/unconsolidated baseline retains this FOR ALL policy, which also
-- participates in SELECT. Cache only the two request-constant predicates.
-- Alter only the exact known legacy expression, never overwrite hosted drift.
DO $owner_policy$
DECLARE
  q text;
  w text;
  expected text := 'campusone_is_ownerorcampusone_caller_role=''admin''::text';
BEGIN
  SELECT qual, with_check INTO q,w FROM pg_catalog.pg_policies
   WHERE schemaname='public' AND tablename='notices'
     AND policyname='notices_owner_manage' AND cmd='ALL';
  IF FOUND THEN
    IF lower(regexp_replace(replace(q,'public.',''), '[()[:space:]]','','g')) = expected
       AND lower(regexp_replace(replace(w,'public.',''), '[()[:space:]]','','g')) = expected THEN
      ALTER POLICY notices_owner_manage ON public.notices
        USING ((SELECT public.campusone_is_owner()) OR (SELECT public.campusone_caller_role()) = 'ADMIN')
        WITH CHECK ((SELECT public.campusone_is_owner()) OR (SELECT public.campusone_caller_role()) = 'ADMIN');
    ELSIF q !~* 'select[[:space:]]+(public\.)?campusone_is_owner\('
       OR q !~* 'select[[:space:]]+(public\.)?campusone_caller_role\('
       OR w !~* 'select[[:space:]]+(public\.)?campusone_is_owner\('
       OR w !~* 'select[[:space:]]+(public\.)?campusone_caller_role\(' THEN
      RAISE EXCEPTION 'Unknown notices_owner_manage expression; review before optimizing';
    END IF;
  END IF;
END
$owner_policy$;

NOTIFY pgrst, 'reload schema';
