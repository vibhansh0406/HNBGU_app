-- Approved Moderators may publish content to any valid HNBGU audience.
-- This removes profile-campus/course/semester/section locking while preserving
-- server-side role approval, catalog validation, and CR exact-section limits.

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
  v_all_campuses boolean := false;
  v_all_courses boolean := false;
  v_all_semesters boolean := false;
  v_all_sections boolean := false;
  v_is_entire boolean := false;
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

  -- Approved Moderators are not bound to the campus/course/semester/section
  -- stored on their own profile. They may select any catalog audience,
  -- multiple campuses/courses, All options, or Entire HNBGU.
  if v_profile.role = 'MODERATOR' then
    if v_profile.is_moderator_approved is distinct from true then
      raise exception 'Moderator approval is required to publish content';
    end if;

    if public.campusone_audience_target_is_valid(v_audience) then
      if (v_audience ? 'isEntireUniversity' and jsonb_typeof(v_audience -> 'isEntireUniversity') <> 'boolean')
         or (v_audience ? 'allCampuses' and jsonb_typeof(v_audience -> 'allCampuses') <> 'boolean')
         or (v_audience ? 'allCourses' and jsonb_typeof(v_audience -> 'allCourses') <> 'boolean')
         or (v_audience ? 'allSemesters' and jsonb_typeof(v_audience -> 'allSemesters') <> 'boolean')
         or (v_audience ? 'allSections' and jsonb_typeof(v_audience -> 'allSections') <> 'boolean') then
        raise exception 'Audience flags must be boolean values';
      end if;

      v_is_entire := coalesce(v_audience ->> 'isEntireUniversity', 'false') = 'true';
      v_all_campuses := coalesce(v_audience ->> 'allCampuses', 'false') = 'true';
      v_all_courses := coalesce(v_audience ->> 'allCourses', 'false') = 'true';
      v_all_semesters := coalesce(v_audience ->> 'allSemesters', 'false') = 'true';
      v_all_sections := coalesce(v_audience ->> 'allSections', 'false') = 'true';

      if v_is_entire then
        if v_all_campuses or v_all_courses or v_all_semesters or v_all_sections
           or jsonb_array_length(v_audience -> 'campuses') > 0
           or jsonb_array_length(v_audience -> 'courseIds') > 0
           or jsonb_array_length(v_audience -> 'semesters') > 0
           or jsonb_array_length(v_audience -> 'sections') > 0 then
          raise exception 'Entire HNBGU audience cannot be combined with narrower selectors';
        end if;
      else
        if (v_all_campuses and jsonb_array_length(v_audience -> 'campuses') > 0)
           or (v_all_courses and jsonb_array_length(v_audience -> 'courseIds') > 0)
           or (v_all_semesters and jsonb_array_length(v_audience -> 'semesters') > 0)
           or (v_all_sections and jsonb_array_length(v_audience -> 'sections') > 0) then
          raise exception 'All audience selectors must not include explicit values';
        end if;

        if not v_all_campuses and exists (
          select 1 from jsonb_array_elements_text(v_audience -> 'campuses') item(value)
          where item.value not in (
            'Birla Campus, Srinagar (Garhwal)',
            'Chauras Campus, Srinagar (Garhwal)'
          )
        ) then
          raise exception 'Audience contains an unknown HNBGU campus';
        end if;

        if not v_all_courses and exists (
          select 1 from jsonb_array_elements_text(v_audience -> 'courseIds') item(value)
          where item.value not in (
            'bsc_cs', 'bsc_life', 'bsc_phy', 'bsc_chem', 'bsc_math', 'bsc_bot',
            'bsc_zoo', 'bsc_micro', 'bsc_biochem', 'bsc_biotech', 'bsc_geology',
            'bsc_stats', 'bsc_geog', 'bsc_anthro', 'bsc_econ', 'bsc_defence',
            'bsc_yogic', 'bsc_forestry', 'bsc_horti', 'ba_hons', 'ba_jmc',
            'bcom', 'bba', 'btech_cse', 'btech_ece', 'btech_it', 'btech_me',
            'btech_ie', 'bpharm', 'bhm', 'bed', 'bped', 'blib'
          )
        ) then
          raise exception 'Audience contains an unknown HNBGU course';
        end if;

        if not v_all_semesters and exists (
          select 1 from jsonb_array_elements_text(v_audience -> 'semesters') item(value)
          where item.value !~ '^[1-8]$'
        ) then
          raise exception 'Audience contains an invalid semester';
        end if;

        if not v_all_sections and exists (
          select 1 from jsonb_array_elements_text(v_audience -> 'sections') item(value)
          where upper(item.value) not in ('A', 'B', 'C')
        ) then
          raise exception 'Audience contains an invalid section';
        end if;
      end if;

      -- Shared-feed rows are required even when the selected audience happens
      -- to be exactly the Moderator's own profile section.
      if tg_table_name <> 'campus_events'
         and v_row ->> 'section_key' is distinct from 'global' then
        raise exception 'Moderator audience content must use the shared feed key';
      end if;

      return new;
    end if;

    -- Compatibility for older app builds: retain only the Moderator's own
    -- exact-section legacy write when no audience JSON was supplied.
    if v_row ->> 'section_key' is distinct from public.campusone_own_section_key()
       or v_audience is not null then
      raise exception 'Update CampusOne to publish with an audience selector';
    end if;
    return new;
  end if;

  -- CRs and other non-admin roles retain the existing exact-profile scope.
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

  if tg_table_name = 'campus_events' then
    if not v_target_is_exact
       or v_row ->> 'college_id' is distinct from v_profile.college_id then
      raise exception 'This role can only publish to its assigned academic section';
    end if;
  elsif v_target_is_exact then
    if v_row ->> 'section_key' is distinct from public.campusone_own_section_key() then
      raise exception 'This role can only publish to its assigned academic section';
    end if;
  else
    if v_row ->> 'section_key' is distinct from public.campusone_own_section_key()
       or public.campusone_audience_target_is_valid(v_audience) then
      raise exception 'This role cannot publish outside its assigned academic section';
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
