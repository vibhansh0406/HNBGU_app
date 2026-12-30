-- Append timetable imports without deleting other subjects; keep existing audience and permission gates.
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
  v_import_id uuid := gen_random_uuid();
  v_now bigint := (extract(epoch from now()) * 1000)::bigint;
  v_errors jsonb := '[]'::jsonb;
  v_row record;
  v_section_key text;
  v_count integer := 0;
  v_course_code text := btrim(coalesce(p_course_code, ''));
  v_course_name text := btrim(coalesce(p_course_name, ''));
  v_section text := upper(btrim(coalesce(p_section, '')));
  v_academic_year text := btrim(coalesce(p_academic_year, ''));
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

  if not (public.campusone_is_owner() or public.campusone_has_permission('MANAGE_TIMETABLE')) then
    return jsonb_build_object('ok', false, 'error', 'Not authorized to publish timetables');
  end if;

  if v_course_code = '' then
    return jsonb_build_object('ok', false, 'error', 'course_code is required');
  end if;
  if p_semester is null or p_semester not between 1 and 12 then
    return jsonb_build_object('ok', false, 'error', 'semester must be between 1 and 12');
  end if;
  if v_section = '' then
    return jsonb_build_object('ok', false, 'error', 'section is required');
  end if;
  -- Accept the previously shipped Android client's four-digit closing year.
  if v_academic_year ~ '^[0-9]{4}-[0-9]{4}$' then
    v_academic_year := left(v_academic_year, 5) || right(v_academic_year, 2);
  end if;
  if v_academic_year !~ '^[0-9]{4}-[0-9]{2}$' then
    return jsonb_build_object('ok', false, 'error', 'academic_year must look like 2026-27');
  end if;
  if p_slots is null or jsonb_typeof(p_slots) <> 'array' or jsonb_array_length(p_slots) = 0 then
    return jsonb_build_object('ok', false, 'error', 'The CSV contains no timetable rows');
  end if;

  -- Normalize legacy Android field names.
  select jsonb_agg(item || jsonb_build_object(
    'day', coalesce(item->'day', item->'day_of_week'),
    'room', coalesce(item->'room', item->'room_number'),
    'row_no', coalesce(item->'row_no', to_jsonb(ord))
  ) order by ord) into p_slots
  from jsonb_array_elements(p_slots) with ordinality as x(item, ord);

  for v_row in
    select * from jsonb_to_recordset(p_slots) as x(
      row_no integer,
      day integer,
      subject_code text,
      subject_name text,
      start_time text,
      end_time text,
      room text
    )
  loop
    if v_row.day is null or v_row.day not between 1 and 7 then
      v_errors := v_errors || jsonb_build_array(jsonb_build_object(
        'row', coalesce(v_row.row_no, 0), 'error', 'Day must be between 1 (Monday) and 7 (Sunday)'));
    end if;
    if coalesce(v_row.subject_code, '') = '' then
      v_errors := v_errors || jsonb_build_array(jsonb_build_object(
        'row', coalesce(v_row.row_no, 0), 'error', 'subject_code is required'));
    end if;
    if coalesce(v_row.subject_name, '') = '' then
      v_errors := v_errors || jsonb_build_array(jsonb_build_object(
        'row', coalesce(v_row.row_no, 0), 'error', 'subject_name is required'));
    end if;
    if coalesce(v_row.start_time, '') !~ '^([01][0-9]|2[0-3]):[0-5][0-9]$' then
      v_errors := v_errors || jsonb_build_array(jsonb_build_object(
        'row', coalesce(v_row.row_no, 0), 'error', 'start_time must use HH:mm'));
    end if;
    if coalesce(v_row.end_time, '') !~ '^([01][0-9]|2[0-3]):[0-5][0-9]$' then
      v_errors := v_errors || jsonb_build_array(jsonb_build_object(
        'row', coalesce(v_row.row_no, 0), 'error', 'end_time must use HH:mm'));
    end if;
    if coalesce(v_row.start_time, '') <> ''
       and coalesce(v_row.end_time, '') <> ''
       and v_row.end_time <= v_row.start_time then
      v_errors := v_errors || jsonb_build_array(jsonb_build_object(
        'row', coalesce(v_row.row_no, 0), 'error', 'end_time must be after start_time'));
    end if;
  end loop;

  if jsonb_array_length(v_errors) > 0 then
    return jsonb_build_object('ok', false, 'error', 'Validation failed', 'errors', v_errors);
  end if;

  if exists (
    select 1
      from jsonb_to_recordset(p_slots) as x(
        row_no integer, day integer, subject_code text, subject_name text,
        start_time text, end_time text, room text)
     group by x.day, x.start_time
    having count(*) > 1
  ) then
    return jsonb_build_object('ok', false, 'error', 'Duplicate day/start_time entries in the CSV');
  end if;

  v_section_key := lower(v_course_code) || '_sem' || p_semester || '_sec' || v_section;

  -- Serialize publishes for the same source scope and academic year.
  perform pg_advisory_xact_lock(hashtextextended(v_section_key || '|' || v_academic_year, 0));
  if exists (
    select 1 from public.timetable_slots s
    join jsonb_to_recordset(p_slots) as x(day integer, start_time text, end_time text)
      on s.day_of_week = x.day
     and left(s.start_time::text, 5) < x.end_time
     and left(s.end_time::text, 5) > x.start_time
    where s.course_code = v_course_code and s.semester = p_semester
      and upper(s.section) = v_section and s.academic_year = v_academic_year
      and (s.audience is null or s.audience = '{}'::jsonb
           or (s.audience @> p_audience and p_audience @> s.audience))
  ) then
    return jsonb_build_object('ok', false, 'error', 'A class already occupies this time for the selected audience. Remove the conflicting slot before adding it again.');
  end if;

  insert into public.timetable_imports (
    id, course_code, course_name, semester, section, academic_year,
    file_name, row_count, status, uploaded_by, uploaded_by_email, created_at
  ) values (
    v_import_id, v_course_code, v_course_name, p_semester, v_section, v_academic_year,
    coalesce(p_file_name, ''), jsonb_array_length(p_slots), 'PUBLISHED',
    auth.uid(), public.campusone_caller_email(), v_now
  );

  insert into public.timetable_slots (
    id, section_key, subject_id, subject_name, subject_code,
    room_number, day_of_week, start_time, end_time, is_elective, updated_at,
    course_code, course_name, semester, section, academic_year, import_id, audience
  )
  select v_import_id::text || '_' || row_number() over (order by x.row_no),
         case when v_global then 'global' else v_section_key end,
         coalesce(x.subject_code, ''),
         coalesce(x.subject_name, ''),
         coalesce(x.subject_code, ''),
         coalesce(x.room, ''),
         x.day,
         x.start_time,
         x.end_time,
         false,
         v_now,
         v_course_code,
         v_course_name,
         p_semester,
         v_section,
         v_academic_year,
         v_import_id,
         p_audience
    from jsonb_to_recordset(p_slots) as x(
      row_no integer, day integer, subject_code text, subject_name text,
      start_time text, end_time text, room text);

  get diagnostics v_count = row_count;

  perform public.campusone_audit(
    'timetable_publish', 'timetable_import', v_import_id::text,
    jsonb_build_object(
      'courseCode', v_course_code,
      'courseName', v_course_name,
      'semester', p_semester,
      'section', v_section,
      'academicYear', v_academic_year,
      'rowCount', v_count
    ),
    'SUCCESS'
  );

  return jsonb_build_object(
    'ok', true,
    'importId', v_import_id,
    'rowCount', v_count,
    'sectionKey', v_section_key, 'audienceApplied', true
  );
exception when others then
  return jsonb_build_object('ok', false, 'error', sqlerrm);
end;
$$;

revoke execute on function public.campusone_publish_timetable(text,text,integer,text,text,text,jsonb,jsonb) from public, anon;
grant execute on function public.campusone_publish_timetable(text,text,integer,text,text,text,jsonb,jsonb) to authenticated;
