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
  v_target_is_exact boolean := false;
  v_target_is_moderator_course boolean := false;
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

  if public.campusone_audience_target_is_valid(v_audience) then
    v_target_is_exact :=
      coalesce(v_audience ->> 'isEntireUniversity', 'false') = 'false'
      and coalesce(v_audience ->> 'allCampuses', 'false') = 'false'
      and coalesce(v_audience ->> 'allCourses', 'false') = 'false'
      and coalesce(v_audience ->> 'allSemesters', 'false') = 'false'
      and coalesce(v_audience ->> 'allSections', 'false') = 'false'
      and v_audience -> 'campuses' = jsonb_build_array(v_profile.college_name)
      and v_audience -> 'courseIds' = jsonb_build_array(v_profile.course_id)
      and v_audience -> 'semesters' = jsonb_build_array(v_profile.semester)
      and v_audience -> 'sections' = jsonb_build_array(upper(v_profile.section));
  end if;

  -- Approved Moderators may select one HNBGU campus and one listed course,
  -- then target any valid semester/section within that selected academic scope.
  -- The campus and course options are mirrored by HnbguAcademicCatalog in the app.
  if v_profile.role = 'MODERATOR'
     and v_profile.is_moderator_approved = true
     and public.campusone_audience_target_is_valid(v_audience)
     and coalesce(v_audience ->> 'isEntireUniversity', 'false') = 'false'
     and coalesce(v_audience ->> 'allCampuses', 'false') = 'false'
     and coalesce(v_audience ->> 'allCourses', 'false') = 'false'
     and jsonb_array_length(v_audience -> 'campuses') = 1
     and jsonb_build_array(
       'Birla Campus, Srinagar (Garhwal)',
       'Chauras Campus, Srinagar (Garhwal)'
     ) @> (v_audience -> 'campuses')
     and jsonb_array_length(v_audience -> 'courseIds') = 1
     and jsonb_build_array(
       'bsc_cs', 'bsc_life', 'bsc_phy', 'bsc_chem', 'bsc_math', 'bsc_bot',
       'bsc_zoo', 'bsc_micro', 'bsc_biochem', 'bsc_biotech', 'bsc_geology',
       'bsc_stats', 'bsc_geog', 'bsc_anthro', 'bsc_econ', 'bsc_defence',
       'bsc_yogic', 'bsc_forestry', 'bsc_horti', 'ba_hons', 'ba_jmc',
       'bcom', 'bba', 'btech_cse', 'btech_ece', 'btech_it', 'btech_me',
       'btech_ie', 'bpharm', 'bhm', 'bed', 'bped', 'blib'
     ) @> (v_audience -> 'courseIds') then
    v_target_is_moderator_course :=
      case
        when coalesce(v_audience ->> 'allSemesters', 'false') = 'true' then true
        when jsonb_typeof(v_audience -> 'semesters') <> 'array' then false
        else
          jsonb_array_length(v_audience -> 'semesters') > 0
          and not exists (
            select 1
              from jsonb_array_elements_text(v_audience -> 'semesters') as item(value)
             where item.value !~ '^[1-8]

  if tg_table_name = 'campus_events' then
    if not (v_target_is_exact or v_target_is_moderator_course)
       or v_row ->> 'college_id' is distinct from v_profile.college_id then
      raise exception 'Publish only to your assigned campus and academic scope';
    end if;
  else
    if v_target_is_exact then
      if v_row ->> 'section_key' is distinct from public.campusone_own_section_key() then
        raise exception 'Exact-section content must use your assigned section key';
      end if;
    elsif v_target_is_moderator_course then
      if v_row ->> 'section_key' not in ('global', public.campusone_own_section_key()) then
        raise exception 'Moderator course-scope content must use the shared feed key';
      end if;
    else
      -- Preserve old clients' exact-section writes when they omit audience JSON.
      if v_row ->> 'section_key' is distinct from public.campusone_own_section_key()
         or public.campusone_audience_target_is_valid(v_audience) then
        raise exception 'Non-admin publishers cannot choose an audience outside their authorized scope';
      end if;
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

          )
      end
      and
      case
        when coalesce(v_audience ->> 'allSections', 'false') = 'true' then true
        when jsonb_typeof(v_audience -> 'sections') <> 'array' then false
        else
          jsonb_array_length(v_audience -> 'sections') > 0
          and not exists (
            select 1
              from jsonb_array_elements_text(v_audience -> 'sections') as item(value)
             where upper(item.value) not in ('A', 'B', 'C')
          )
      end;
  end if;

  if tg_table_name = 'campus_events' then
    if not (v_target_is_exact or v_target_is_moderator_course)
       or v_row ->> 'college_id' is distinct from v_profile.college_id then
      raise exception 'Publish only to your assigned campus and academic scope';
    end if;
  else
    if v_target_is_exact then
      if v_row ->> 'section_key' is distinct from public.campusone_own_section_key() then
        raise exception 'Exact-section content must use your assigned section key';
      end if;
    elsif v_target_is_moderator_course then
      if v_row ->> 'section_key' not in ('global', public.campusone_own_section_key()) then
        raise exception 'Moderator course-scope content must use the shared feed key';
      end if;
    else
      -- Preserve old clients' exact-section writes when they omit audience JSON.
      if v_row ->> 'section_key' is distinct from public.campusone_own_section_key()
         or public.campusone_audience_target_is_valid(v_audience) then
        raise exception 'Non-admin publishers cannot choose an audience outside their authorized scope';
      end if;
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
