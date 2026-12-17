-- Keep Moderator and CR publication inside their assigned academic scope.
-- Approved Moderators may target multiple semesters/sections inside their
-- assigned campus and exact appointed course. This does not widen RLS policies.

create or replace function public.campusone_audience_target_is_valid(p_audience jsonb)
returns boolean
language sql
immutable
set search_path = public
as $$
  select case
    when p_audience is null or jsonb_typeof(p_audience) <> 'object' then false
    when jsonb_typeof(p_audience -> 'campuses') <> 'array'
      or jsonb_typeof(p_audience -> 'courseIds') <> 'array'
      or jsonb_typeof(p_audience -> 'semesters') <> 'array'
      or jsonb_typeof(p_audience -> 'sections') <> 'array' then false
    else
      coalesce(p_audience ->> 'isEntireUniversity', 'false') = 'true'
      or (
        (
          coalesce(p_audience ->> 'allCampuses', 'false') = 'true'
          or jsonb_array_length(p_audience -> 'campuses') > 0
        )
        and (
          coalesce(p_audience ->> 'allCourses', 'false') = 'true'
          or jsonb_array_length(p_audience -> 'courseIds') > 0
        )
        and (
          coalesce(p_audience ->> 'allSemesters', 'false') = 'true'
          or jsonb_array_length(p_audience -> 'semesters') > 0
        )
        and (
          coalesce(p_audience ->> 'allSections', 'false') = 'true'
          or jsonb_array_length(p_audience -> 'sections') > 0
        )
      )
  end;
$$;


create or replace function public.campusone_own_section_key()
returns text
language sql
stable
security definer
set search_path = public
as $$
  select p.college_id || '_' || p.course_id || '_sem' || p.semester || '_sec' || p.section
    from public.profiles p
   where p.id = auth.uid();
$$;
revoke execute on function public.campusone_own_section_key() from public, anon;
grant execute on function public.campusone_own_section_key() to authenticated;
