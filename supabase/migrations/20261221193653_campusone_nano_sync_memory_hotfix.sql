-- CampusOne online hotfix: reduce per-row RLS overhead without changing predicates.
SET LOCAL lock_timeout = '2s';
SET LOCAL statement_timeout = '20s';
SET LOCAL search_path = public, pg_catalog;
ALTER POLICY "academic_calendar_events_read_scoped" ON public."academic_calendar_events" USING (((SELECT public.campusone_is_owner()) OR (SELECT public.campusone_has_permission('MANAGE_TIMETABLE'::text)) OR (EXISTS ( SELECT 1
   FROM profiles p
  WHERE ((p.id = ( SELECT auth.uid() AS uid)) AND (COALESCE(((academic_calendar_events.audience ->> 'isEntireUniversity'::text))::boolean, false) OR ((COALESCE(((academic_calendar_events.audience ->> 'allCampuses'::text))::boolean, false) OR (COALESCE((academic_calendar_events.audience -> 'campuses'::text), '[]'::jsonb) ? p.college_name)) AND (COALESCE(((academic_calendar_events.audience ->> 'allCourses'::text))::boolean, false) OR (COALESCE((academic_calendar_events.audience -> 'courseIds'::text), '[]'::jsonb) ? p.course_id)) AND (COALESCE(((academic_calendar_events.audience ->> 'allSemesters'::text))::boolean, false) OR (COALESCE((academic_calendar_events.audience -> 'semesters'::text), '[]'::jsonb) @> jsonb_build_array(p.semester))) AND (COALESCE(((academic_calendar_events.audience ->> 'allSections'::text))::boolean, false) OR (COALESCE((academic_calendar_events.audience -> 'sections'::text), '[]'::jsonb) ? upper(COALESCE(p.section, ''::text)))))))))));
ALTER POLICY "campusone_read_lost_found_items" ON public."lost_found_items" USING (((COALESCE(is_hidden, false) = false) OR (poster_uid = (( SELECT auth.uid() AS uid))::text) OR (SELECT public.campusone_has_permission('MODERATE_REPORTS'::text))));
ALTER POLICY "notices_delete_moderators" ON public."notices" USING (((SELECT public.campusone_is_owner()) OR ((SELECT public.campusone_caller_role()) = 'ADMIN'::text) OR (((SELECT public.campusone_caller_role()) = 'MODERATOR'::text) AND (is_official = false) AND (EXISTS ( SELECT 1
   FROM profiles p
  WHERE ((p.id = ( SELECT auth.uid() AS uid)) AND ((notices.section_key = 'global'::text) OR ("left"(notices.section_key, (length(p.college_id) + 1)) = (p.college_id || '_'::text)))))))));
ALTER POLICY "notices_moderator_manage" ON public."notices" USING ((((SELECT public.campusone_caller_role()) = 'MODERATOR'::text) AND (is_official = false) AND (EXISTS ( SELECT 1
   FROM profiles p
  WHERE ((p.id = ( SELECT auth.uid() AS uid)) AND ((notices.section_key = 'global'::text) OR ("left"(notices.section_key, (length(p.college_id) + 1)) = (p.college_id || '_'::text)))))))) WITH CHECK ((((SELECT public.campusone_caller_role()) = 'MODERATOR'::text) AND (is_official = false) AND (author_uid = (( SELECT auth.uid() AS uid))::text) AND (author_role = 'MODERATOR'::text) AND (EXISTS ( SELECT 1
   FROM profiles p
  WHERE ((p.id = ( SELECT auth.uid() AS uid)) AND ((notices.section_key = 'global'::text) OR ("left"(notices.section_key, (length(p.college_id) + 1)) = (p.college_id || '_'::text))))))));
ALTER POLICY "notices_owner_manage" ON public."notices" USING (((SELECT public.campusone_is_owner()) OR ((SELECT public.campusone_caller_role()) = 'ADMIN'::text))) WITH CHECK (((SELECT public.campusone_is_owner()) OR ((SELECT public.campusone_caller_role()) = 'ADMIN'::text)));
ALTER POLICY "campusone_read_study_resources" ON public."study_resources" USING ((((COALESCE(is_hidden, false) = false) AND (COALESCE(is_flagged, false) = false)) OR (SELECT public.campusone_is_staff()) OR (SELECT public.campusone_has_permission('MODERATE_REPORTS'::text))));
ALTER POLICY "campusone_read_own_timetable" ON public."timetable_slots" USING (((SELECT public.campusone_is_owner()) OR ((SELECT public.campusone_caller_role()) = 'ADMIN'::text) OR (EXISTS ( SELECT 1
   FROM profiles p
  WHERE ((p.id = ( SELECT auth.uid() AS uid)) AND (((NOT COALESCE(((timetable_slots.audience ->> 'isEntireUniversity'::text))::boolean, false)) AND (NOT COALESCE(((timetable_slots.audience ->> 'allCampuses'::text))::boolean, false)) AND (jsonb_array_length(COALESCE((timetable_slots.audience -> 'campuses'::text), '[]'::jsonb)) = 0) AND (NOT COALESCE(((timetable_slots.audience ->> 'allCourses'::text))::boolean, false)) AND (jsonb_array_length(COALESCE((timetable_slots.audience -> 'courseIds'::text), '[]'::jsonb)) = 0) AND (NOT COALESCE(((timetable_slots.audience ->> 'allSemesters'::text))::boolean, false)) AND (jsonb_array_length(COALESCE((timetable_slots.audience -> 'semesters'::text), '[]'::jsonb)) = 0) AND (NOT COALESCE(((timetable_slots.audience ->> 'allSections'::text))::boolean, false)) AND (jsonb_array_length(COALESCE((timetable_slots.audience -> 'sections'::text), '[]'::jsonb)) = 0) AND (p.semester = timetable_slots.semester) AND (upper(COALESCE(p.section, ''::text)) = upper(timetable_slots.section)) AND ((p.course_id = timetable_slots.course_code) OR ((p.course_name <> ''::text) AND (p.course_name = timetable_slots.course_name)))) OR COALESCE(((timetable_slots.audience ->> 'isEntireUniversity'::text))::boolean, false) OR ((COALESCE(((timetable_slots.audience ->> 'allCampuses'::text))::boolean, false) OR (COALESCE((timetable_slots.audience -> 'campuses'::text), '[]'::jsonb) ? p.college_name)) AND (COALESCE(((timetable_slots.audience ->> 'allCourses'::text))::boolean, false) OR (COALESCE((timetable_slots.audience -> 'courseIds'::text), '[]'::jsonb) ? p.course_id)) AND (COALESCE(((timetable_slots.audience ->> 'allSemesters'::text))::boolean, false) OR (COALESCE((timetable_slots.audience -> 'semesters'::text), '[]'::jsonb) @> jsonb_build_array(p.semester))) AND (COALESCE(((timetable_slots.audience ->> 'allSections'::text))::boolean, false) OR (COALESCE((timetable_slots.audience -> 'sections'::text), '[]'::jsonb) @> jsonb_build_array(upper(COALESCE(p.section, ''::text))))))))))));
-- Preserve string-valued RPC contract and caller RLS. Hash each row before aggregation to reduce aggregate memory.
CREATE OR REPLACE FUNCTION public.campusone_sync_fingerprint(p_section_key text, p_college_id text)
RETURNS jsonb LANGUAGE sql STABLE SECURITY INVOKER SET search_path = pg_catalog
AS $function$
 SELECT jsonb_build_object(
    'notices', (SELECT coalesce(md5(string_agg(md5(t::text), '|' ORDER BY t.id)), 'empty') FROM public.notices t WHERE section_key IN (p_section_key, 'global')),
    'assignments', (SELECT coalesce(md5(string_agg(md5(t::text), '|' ORDER BY t.id)), 'empty') FROM public.assignments t WHERE section_key IN (p_section_key, 'global')),
    'exams', (SELECT coalesce(md5(string_agg(md5(t::text), '|' ORDER BY t.id)), 'empty') FROM public.exams t WHERE section_key = p_section_key),
    'study_resources', (SELECT coalesce(md5(string_agg(md5(t::text), '|' ORDER BY t.id)), 'empty') FROM public.study_resources t WHERE section_key IN (p_section_key, 'global')),
    'campus_events', (SELECT coalesce(md5(string_agg(md5(t::text), '|' ORDER BY t.id)), 'empty') FROM public.campus_events t WHERE college_id = p_college_id),
    'lost_found_items', (SELECT coalesce(md5(string_agg(md5(t::text), '|' ORDER BY t.id)), 'empty') FROM public.lost_found_items t WHERE college_id = p_college_id),
    'deleted_content', public.campusone_deleted_content_fingerprint(p_section_key, p_college_id)
 );
$function$;
REVOKE EXECUTE ON FUNCTION public.campusone_sync_fingerprint(text,text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.campusone_sync_fingerprint(text,text) TO authenticated, service_role;
