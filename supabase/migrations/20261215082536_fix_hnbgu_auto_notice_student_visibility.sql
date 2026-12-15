-- Repair student visibility for university-wide HNBGU automatic notices.
-- The ingestion service has no student profile, so author-college matching
-- must not block globally published HNBGU_AUTO rows.

-- This migration sorts before the moderation migration, so make its schema
-- dependencies self-contained instead of relying on a later timestamp.
alter table public.notices
  add column if not exists posted_by uuid;

create or replace function public.campusone_notice_author_college(p_author_uid text, p_posted_by uuid)
returns text
language sql
stable
security definer
set search_path = pg_catalog, public
as $function$
  select p.college_id
    from public.profiles p
   where p.id = coalesce(
     case
       when p_author_uid ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
       then p_author_uid::uuid
       else null
     end,
     p_posted_by
   )
   limit 1;
$function$;

revoke all on function public.campusone_notice_author_college(text, uuid) from public, anon;
grant execute on function public.campusone_notice_author_college(text, uuid) to authenticated;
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
           -- The canonical profiles schema has no academic_session column.
           -- Legacy session targeting is not evaluated in this RLS policy.
         )
       )
  )
);

notify pgrst, 'reload schema';
