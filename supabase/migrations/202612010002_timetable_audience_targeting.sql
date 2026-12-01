-- Audience-aware timetable publishing.
-- The legacy seven-argument RPC remains intact for older clients. The new
-- overload calls it, then attaches the target and marks cross-scope rows global.
-- Non-owner publishers are restricted to their own exact profile scope.

drop policy if exists "campusone_read_own_timetable" on public.timetable_slots;
create policy "campusone_read_own_timetable" on public.timetable_slots
  for select to authenticated
  using (
    public.campusone_is_owner()
    or public.campusone_caller_role() = 'ADMIN'
    or exists (
      select 1
        from public.profiles p
       where p.id = auth.uid()
         and (
           (
             -- Preserve exact-scope visibility for legacy rows only. New valid
             -- audience rows must pass the audience matcher below as well.
             not coalesce((timetable_slots.audience ->> 'isEntireUniversity')::boolean, false)
             and not coalesce((timetable_slots.audience ->> 'allCampuses')::boolean, false)
             and jsonb_array_length(coalesce(timetable_slots.audience -> 'campuses', '[]'::jsonb)) = 0
             and not coalesce((timetable_slots.audience ->> 'allCourses')::boolean, false)
             and jsonb_array_length(coalesce(timetable_slots.audience -> 'courseIds', '[]'::jsonb)) = 0
             and not coalesce((timetable_slots.audience ->> 'allSemesters')::boolean, false)
             and jsonb_array_length(coalesce(timetable_slots.audience -> 'semesters', '[]'::jsonb)) = 0
             and not coalesce((timetable_slots.audience ->> 'allSections')::boolean, false)
             and jsonb_array_length(coalesce(timetable_slots.audience -> 'sections', '[]'::jsonb)) = 0
             and p.semester = timetable_slots.semester
             and upper(coalesce(p.section, '')) = upper(timetable_slots.section)
             and (
               p.course_id = timetable_slots.course_code
               or (p.course_name <> '' and p.course_name = timetable_slots.course_name)
             )
           )
           or coalesce((timetable_slots.audience ->> 'isEntireUniversity')::boolean, false)
           or (
             (coalesce((timetable_slots.audience ->> 'allCampuses')::boolean, false)
               or coalesce(timetable_slots.audience -> 'campuses', '[]'::jsonb) ? p.college_name)
             and
             (coalesce((timetable_slots.audience ->> 'allCourses')::boolean, false)
               or coalesce(timetable_slots.audience -> 'courseIds', '[]'::jsonb) ? p.course_id)
             and
             (coalesce((timetable_slots.audience ->> 'allSemesters')::boolean, false)
               or coalesce(timetable_slots.audience -> 'semesters', '[]'::jsonb) @> jsonb_build_array(p.semester))
             and
             (coalesce((timetable_slots.audience ->> 'allSections')::boolean, false)
               or coalesce(timetable_slots.audience -> 'sections', '[]'::jsonb) @> jsonb_build_array(upper(coalesce(p.section, ''))))
           )
         )
    )
  );

create or replace function public.campusone_publish_timetable(
  p_course_code text,
  p_course_name text,
  p_semester integer,
  p_section text,
  p_academic_year text,
  p_file_name text,
  p_slots jsonb,
  p_audience jsonb
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_result jsonb;
  v_import_id uuid;
  v_profile public.profiles%rowtype;
  v_can_target_wide boolean := public.campusone_is_owner()
    or (public.campusone_caller_role() = 'ADMIN' and public.campusone_is_staff());
  v_is_entire boolean;
  v_all_campuses boolean;
  v_all_courses boolean;
  v_all_semesters boolean;
  v_all_sections boolean;
  v_is_exact_scope boolean := false;
  v_is_moderator_course_scope boolean := false;
  v_scope_normalized text;
  v_profile_course_normalized text;
  v_broad boolean;
  v_global boolean;
begin
  if p_audience is null or jsonb_typeof(p_audience) <> 'object'
     or jsonb_typeof(p_audience -> 'campuses') <> 'array'
     or jsonb_typeof(p_audience -> 'courseIds') <> 'array'
     or jsonb_typeof(p_audience -> 'semesters') <> 'array'
     or jsonb_typeof(p_audience -> 'sections') <> 'array' then
    return jsonb_build_object('ok', false, 'error', 'Invalid timetable audience');
  end if;

  v_is_entire := coalesce((p_audience ->> 'isEntireUniversity')::boolean, false);
  v_all_campuses := coalesce((p_audience ->> 'allCampuses')::boolean, false);
  v_all_courses := coalesce((p_audience ->> 'allCourses')::boolean, false);
  v_all_semesters := coalesce((p_audience ->> 'allSemesters')::boolean, false);
  v_all_sections := coalesce((p_audience ->> 'allSections')::boolean, false);

  if not v_is_entire and not (
    (v_all_campuses or jsonb_array_length(p_audience -> 'campuses') > 0)
    and (v_all_courses or jsonb_array_length(p_audience -> 'courseIds') > 0)
    and (v_all_semesters or jsonb_array_length(p_audience -> 'semesters') > 0)
    and (v_all_sections or jsonb_array_length(p_audience -> 'sections') > 0)
  ) then
    return jsonb_build_object('ok', false, 'error', 'Choose a complete timetable audience');
  end if;

  if not v_can_target_wide then
    select * into v_profile
      from public.profiles p
     where p.id = auth.uid();

    if not found or v_profile.is_suspended then
      return jsonb_build_object('ok', false, 'error', 'An active profile is required to publish a timetable');
    end if;

    v_is_exact_scope :=
      not v_is_entire
      and not v_all_campuses
      and not v_all_courses
      and not v_all_semesters
      and not v_all_sections
      and jsonb_array_length(p_audience -> 'campuses') = 1
      and p_audience -> 'campuses' ->> 0 is not distinct from v_profile.college_name
      and jsonb_array_length(p_audience -> 'courseIds') = 1
      and p_audience -> 'courseIds' ->> 0 is not distinct from v_profile.course_id
      and jsonb_array_length(p_audience -> 'semesters') = 1
      and (p_audience -> 'semesters' ->> 0)::integer is not distinct from v_profile.semester
      and jsonb_array_length(p_audience -> 'sections') = 1
      and upper(p_audience -> 'sections' ->> 0) is not distinct from upper(v_profile.section)
      and btrim(coalesce(p_course_code, '')) = v_profile.course_id
      and p_semester = v_profile.semester
      and upper(btrim(coalesce(p_section, ''))) = upper(v_profile.section);

    v_scope_normalized := regexp_replace(
      regexp_replace(lower(btrim(coalesce(v_profile.moderator_scope, ''))), '(honours|honors|hons)', '', 'g'),
      '[^a-z0-9]', '', 'g'
    );
    v_profile_course_normalized := regexp_replace(
      regexp_replace(lower(btrim(coalesce(v_profile.course_name, ''))), '(honours|honors|hons)', '', 'g'),
      '[^a-z0-9]', '', 'g'
    );

    if v_profile.role = 'MODERATOR'
       and v_profile.is_moderator_approved = true
       and not v_is_entire
       and not v_all_campuses
       and not v_all_courses
       and jsonb_array_length(p_audience -> 'campuses') = 1
       and p_audience -> 'campuses' ->> 0 is not distinct from v_profile.college_name
       and jsonb_array_length(p_audience -> 'courseIds') = 1
       and p_audience -> 'courseIds' ->> 0 is not distinct from v_profile.course_id
       and btrim(coalesce(p_course_code, '')) = v_profile.course_id
       and p_semester = v_profile.semester
       and upper(btrim(coalesce(p_section, ''))) = upper(v_profile.section)
       and v_scope_normalized <> ''
       and (
         v_scope_normalized = regexp_replace(lower(btrim(coalesce(v_profile.course_id, ''))), '[^a-z0-9]', '', 'g')
         or (
           v_profile_course_normalized <> ''
           and (
             v_scope_normalized = v_profile_course_normalized
             or (length(v_scope_normalized) >= 8 and v_profile_course_normalized like '%' || v_scope_normalized)
           )
         )
         or (v_scope_normalized in ('btechcs', 'btechcse') and v_profile.course_id = 'btech_cse')
         or (v_scope_normalized in ('bsccomputerscience', 'bsccs') and v_profile.course_id = 'bsc_cs')
       ) then
      v_is_moderator_course_scope :=
        case
          when v_all_semesters then true
          else
            jsonb_array_length(p_audience -> 'semesters') > 0
            and not exists (
              select 1
                from jsonb_array_elements_text(p_audience -> 'semesters') as item(value)
               where item.value !~ '^[1-8]$'
            )
        end
        and
        case
          when v_all_sections then true
          else
            jsonb_array_length(p_audience -> 'sections') > 0
            and not exists (
              select 1
                from jsonb_array_elements_text(p_audience -> 'sections') as item(value)
               where upper(item.value) not in ('A', 'B', 'C')
            )
        end;
    end if;

    if not (v_is_exact_scope or v_is_moderator_course_scope) then
      return jsonb_build_object(
        'ok', false,
        'error', 'Your account can only publish within its assigned timetable scope'
      );
    end if;
  end if;

  v_broad := v_is_entire or v_all_campuses or v_all_courses or v_all_semesters or v_all_sections
    or jsonb_array_length(p_audience -> 'campuses') > 1
    or jsonb_array_length(p_audience -> 'courseIds') > 1
    or jsonb_array_length(p_audience -> 'semesters') > 1
    or jsonb_array_length(p_audience -> 'sections') > 1;

  v_global := v_broad or jsonb_array_length(p_audience -> 'campuses') <> 1
    or p_audience -> 'courseIds' ->> 0 is distinct from btrim(coalesce(p_course_code, ''))
    or p_audience -> 'semesters' ->> 0 is distinct from p_semester::text
    or upper(p_audience -> 'sections' ->> 0) is distinct from upper(btrim(coalesce(p_section, '')));

  v_result := public.campusone_publish_timetable(
    p_course_code, p_course_name, p_semester, p_section,
    p_academic_year, p_file_name, p_slots
  );

  if coalesce(v_result ->> 'ok', 'false') <> 'true' then
    return v_result;
  end if;

  v_import_id := (v_result ->> 'importId')::uuid;
  update public.timetable_slots
     set audience = p_audience,
         section_key = case when v_global then 'global' else section_key end
   where import_id = v_import_id;

  return v_result || jsonb_build_object('audienceApplied', true);
exception when others then
  return jsonb_build_object('ok', false, 'error', sqlerrm);
end;
$$;

revoke execute on function public.campusone_publish_timetable(text, text, integer, text, text, text, jsonb, jsonb) from public, anon;
grant execute on function public.campusone_publish_timetable(text, text, integer, text, text, text, jsonb, jsonb) to authenticated;
