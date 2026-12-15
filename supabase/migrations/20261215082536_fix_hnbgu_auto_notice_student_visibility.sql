-- Repair student visibility for university-wide HNBGU automatic notices.
-- The ingestion service has no student profile, so author-college matching
-- must not block globally published HNBGU_AUTO rows.
drop policy if exists notices_select_scoped on public.notices;

create policy notices_select_scoped on public.notices
for select to authenticated
using (
  exists (
    select 1
      from public.profiles p
     where p.id = auth.uid()
       and (
         (
           p.role = 'STUDENT'
           and notices.source_origin = 'HNBGU_AUTO'
           and notices.section_key = 'global'
         )
         or public.campusone_notice_author_college(notices.author_uid, notices.posted_by) = p.college_id
       )
       and (
         p.role in ('ADMIN', 'SUPER_ADMIN', 'MODERATOR')
         or (
           p.role = 'CR'
           and (
             notices.section_key = 'global'
             or notices.section_key =
               p.college_id || '_' || p.course_id || '_sem' || p.semester || '_sec' || p.section
           )
         )
         or (
           p.role = 'STUDENT'
           and (
             notices.section_key = 'global'
             or notices.section_key =
               p.college_id || '_' || p.course_id || '_sem' || p.semester || '_sec' || p.section
           )
           and (
             coalesce(jsonb_array_length(notices.audience -> 'courses'), 0) = 0
             or (notices.audience -> 'courses') ? p.course_id
           )
           and (
             coalesce(jsonb_array_length(notices.audience -> 'semesters'), 0) = 0
             or (notices.audience -> 'semesters') ? p.semester::text
           )
           and (
             coalesce(jsonb_array_length(notices.audience -> 'years'), 0) = 0
             or (notices.audience -> 'years') ? (((p.semester + 1) / 2)::text)
           )
           and (
             coalesce(jsonb_array_length(notices.audience -> 'sections'), 0) = 0
             or (notices.audience -> 'sections') ? upper(p.section)
           )
           and (
             coalesce(jsonb_array_length(notices.audience -> 'subjects'), 0) = 0
             or exists (
               select 1
                 from public.subjects s
                where s.id in (
                  select jsonb_array_elements_text(notices.audience -> 'subjects')
                )
                  and s.section_key =
                    p.college_id || '_' || p.course_id || '_sem' || p.semester || '_sec' || p.section
             )
           )
           and (
             coalesce(jsonb_array_length(notices.audience -> 'sessions'), 0) = 0
             or (
               nullif(p.academic_session, '') is not null
               and (notices.audience -> 'sessions') ? p.academic_session
             )
           )
         )
       )
  )
);

notify pgrst, 'reload schema';
