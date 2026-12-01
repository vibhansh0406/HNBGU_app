-- Keep moderator and CR content publication inside the publisher's own
-- academic scope. This is an additional write guard; no RLS permission is widened.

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

create or replace function public.campusone_guard_audience_scope()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  v_profile public.profiles%rowtype;
  v_row jsonb;
  v_audience jsonb;
  v_is_admin boolean;
  v_target_is_exact boolean;
begin
  v_is_admin := public.campusone_is_owner()
    or (
      public.campusone_caller_role() = 'ADMIN'
      and public.campusone_is_staff()
    );

  if v_is_admin then
    return new;
  end if;

  select * into v_profile
    from public.profiles
   where id = auth.uid();

  if not found or v_profile.is_suspended then
    raise exception 'A valid active profile is required to publish content';
  end if;

  v_row := to_jsonb(new);
  v_audience := v_row -> 'audience';

  v_target_is_exact := public.campusone_audience_target_is_valid(v_audience)
    and coalesce(v_audience ->> 'isEntireUniversity', 'false') = 'false'
    and coalesce(v_audience ->> 'allCampuses', 'false') = 'false'
    and coalesce(v_audience ->> 'allCourses', 'false') = 'false'
    and coalesce(v_audience ->> 'allSemesters', 'false') = 'false'
    and coalesce(v_audience ->> 'allSections', 'false') = 'false'
    and v_audience -> 'campuses' = jsonb_build_array(v_profile.college_name)
    and v_audience -> 'courseIds' = jsonb_build_array(v_profile.course_id)
    and v_audience -> 'semesters' = jsonb_build_array(v_profile.semester)
    and v_audience -> 'sections' = jsonb_build_array(upper(v_profile.section));

  if tg_table_name = 'campus_events' then
    if not v_target_is_exact
       or v_row ->> 'college_id' is distinct from v_profile.college_id then
      raise exception 'Non-admin event publishers can only target their assigned campus, course, semester and section';
    end if;
  else
    if v_row ->> 'section_key' is distinct from public.campusone_own_section_key() then
      raise exception 'Non-admin publishers can only write to their assigned academic section';
    end if;

    -- Allow old app versions to keep writing legacy rows into their own exact
    -- section. A global row with no valid target is never accepted.
    if public.campusone_audience_target_is_valid(v_audience) and not v_target_is_exact then
      raise exception 'Non-admin publishers cannot choose a broader audience';
    end if;
  end if;

  return new;
end;
$$;

drop trigger if exists notices_audience_scope_guard on public.notices;
create trigger notices_audience_scope_guard
  before insert or update on public.notices
  for each row execute function public.campusone_guard_audience_scope();

drop trigger if exists assignments_audience_scope_guard on public.assignments;
create trigger assignments_audience_scope_guard
  before insert or update on public.assignments
  for each row execute function public.campusone_guard_audience_scope();

drop trigger if exists study_resources_audience_scope_guard on public.study_resources;
create trigger study_resources_audience_scope_guard
  before insert or update on public.study_resources
  for each row execute function public.campusone_guard_audience_scope();

drop trigger if exists campus_events_audience_scope_guard on public.campus_events;
create trigger campus_events_audience_scope_guard
  before insert or update on public.campus_events
  for each row execute function public.campusone_guard_audience_scope();

revoke execute on function public.campusone_audience_target_is_valid(jsonb) from public, anon;
revoke execute on function public.campusone_guard_audience_scope() from public, anon;
