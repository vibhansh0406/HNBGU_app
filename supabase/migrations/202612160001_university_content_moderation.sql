-- CampusOne: audited hold/release, pin/unpin and delete for shared notices and study resources.
-- Keep this migration self-contained when an installation has not replayed
-- the earlier HNBGU ingestion metadata migration.
alter table public.notices
  add column if not exists source_origin text not null default 'MANUAL',
  add column if not exists posted_by uuid,
  add column if not exists is_hidden boolean not null default false;

alter table public.study_resources
  add column if not exists is_pinned boolean not null default false;

create index if not exists notices_visible_created_idx
  on public.notices (section_key, is_hidden, created_at desc);

-- Restrictive SELECT policy: students cannot read held notices; authorized Admin,
-- Super Admin and approved Moderators retain access to restore or delete them.
drop policy if exists notices_hold_visibility on public.notices;
create policy notices_hold_visibility on public.notices
  as restrictive
  for select
  to authenticated
  using (
    not is_hidden
    or public.campusone_is_owner()
    or (
      public.campusone_caller_role() = 'ADMIN'
      and public.campusone_has_permission('MODERATE_REPORTS')
      and exists (
        select 1 from public.profiles p
         where p.id = auth.uid()
           and p.role = 'ADMIN'
           and coalesce(p.is_suspended, false) is false
      )
    )
    or exists (
      select 1
        from public.profiles p
       where p.id = auth.uid()
         and p.role = 'MODERATOR'
         and p.is_moderator_approved is true
         and coalesce(p.is_suspended, false) is false
    )
  );

-- Enforce the newer AudienceTarget JSON contract inside Postgres as well as
-- in the Android repository. Without this restrictive policy, a scoped global
-- notice could be downloaded by every student and only hidden client-side.
-- Legacy audience JSON (courses/semesters/years/sections/sessions) continues
-- to be governed by the existing notices_select_scoped policy.
drop policy if exists notices_audience_target_visibility on public.notices;
create policy notices_audience_target_visibility on public.notices
  as restrictive
  for select
  to authenticated
  using (
    exists (
      select 1
        from public.profiles p
       where p.id = auth.uid()
         and (
           p.role <> 'STUDENT'
           or not (
             notices.audience ?| array[
               'isEntireUniversity', 'allCampuses', 'campuses',
               'allCourses', 'courseIds', 'allSemesters', 'semesters',
               'allSections', 'sections'
             ]
           )
           or coalesce((notices.audience ->> 'isEntireUniversity')::boolean, false)
           or (
             (
               coalesce((notices.audience ->> 'allCampuses')::boolean, false)
               or (coalesce(notices.audience -> 'campuses', '[]'::jsonb) ? p.college_name)
             )
             and (
               coalesce((notices.audience ->> 'allCourses')::boolean, false)
               or (coalesce(notices.audience -> 'courseIds', '[]'::jsonb) ? p.course_id)
             )
             and (
               coalesce((notices.audience ->> 'allSemesters')::boolean, false)
               or exists (
                 select 1
                   from jsonb_array_elements_text(
                     coalesce(notices.audience -> 'semesters', '[]'::jsonb)
                   ) as semester_value(value)
                  where semester_value.value = p.semester::text
               )
             )
             and (
               coalesce((notices.audience ->> 'allSections')::boolean, false)
               or (coalesce(notices.audience -> 'sections', '[]'::jsonb) ? upper(p.section))
             )
           )
         )
    )
  );

create or replace function public.admin_moderate_content(
  p_target_type text,
  p_target_id text,
  p_action text
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_now bigint := (extract(epoch from now()) * 1000)::bigint;
  v_status text;
  v_authorized boolean := false;
begin
  -- Do not trust the client UI. Only the single Super Admin identity and
  -- active, approved Moderator profiles may mutate shared content.
  v_authorized := public.campusone_is_owner()
    or (
      public.campusone_caller_role() = 'ADMIN'
      and public.campusone_has_permission('MODERATE_REPORTS')
      and exists (
        select 1 from public.profiles p
         where p.id = auth.uid()
           and p.role = 'ADMIN'
           and coalesce(p.is_suspended, false) is false
      )
    )
    or (
      public.campusone_caller_role() = 'MODERATOR'
      and public.campusone_has_permission('MODERATE_REPORTS')
      and exists (
        select 1 from public.profiles p
         where p.id = auth.uid()
           and p.role = 'MODERATOR'
           and p.is_moderator_approved is true
           and coalesce(p.is_suspended, false) is false
      )
    );

  if not v_authorized then
    perform public.campusone_audit(
      'admin_moderate_content',
      p_target_type,
      p_target_id,
      jsonb_build_object('action', p_action),
      'DENIED'
    );
    return jsonb_build_object('ok', false, 'error', 'Only Admin, Super Admin and approved Moderators may manage shared content');
  end if;

  if p_action not in ('HIDE', 'RESTORE', 'DELETE', 'DISMISS', 'PIN', 'UNPIN') then
    return jsonb_build_object('ok', false, 'error', 'Unknown moderation action');
  end if;

  if p_target_type = 'NOTICE' then
    if p_action = 'HIDE' then
      update public.notices set is_hidden = true where id::text = p_target_id;
    elsif p_action = 'RESTORE' then
      update public.notices set is_hidden = false where id::text = p_target_id;
    elsif p_action = 'PIN' then
      update public.notices set is_pinned = true where id::text = p_target_id;
    elsif p_action = 'UNPIN' then
      update public.notices set is_pinned = false where id::text = p_target_id;
    elsif p_action = 'DELETE' then
      delete from public.notices where id::text = p_target_id;
    else
      return jsonb_build_object('ok', false, 'error', 'DISMISS is not supported for notices');
    end if;
    if not found then
      return jsonb_build_object('ok', false, 'error', 'Notice not found');
    end if;

  elsif p_target_type = 'RESOURCE' then
    if p_action = 'HIDE' then
      update public.study_resources set is_hidden = true, is_flagged = false, updated_at = v_now where id = p_target_id;
    elsif p_action = 'RESTORE' then
      update public.study_resources set is_hidden = false, is_flagged = false, updated_at = v_now where id = p_target_id;
    elsif p_action = 'PIN' then
      update public.study_resources set is_pinned = true, updated_at = v_now where id = p_target_id;
    elsif p_action = 'UNPIN' then
      update public.study_resources set is_pinned = false, updated_at = v_now where id = p_target_id;
    elsif p_action = 'DELETE' then
      delete from public.study_resources where id = p_target_id;
    else
      update public.study_resources
         set report_count = 0, is_flagged = false, updated_at = v_now
       where id = p_target_id;
    end if;
    if not found then
      return jsonb_build_object('ok', false, 'error', 'Resource not found');
    end if;

  elsif p_target_type = 'CLUB' then
    if p_action = 'HIDE' then
      update public.clubs set is_approved = false, is_flagged = true, updated_at = v_now where id = p_target_id;
    elsif p_action = 'RESTORE' then
      update public.clubs set is_approved = true, is_flagged = false, updated_at = v_now where id = p_target_id;
    elsif p_action = 'DELETE' then
      delete from public.clubs where id = p_target_id;
    elsif p_action = 'DISMISS' then
      update public.clubs set is_flagged = false, updated_at = v_now where id = p_target_id;
    else
      return jsonb_build_object('ok', false, 'error', 'Pin actions are not supported for clubs');
    end if;

  elsif p_target_type = 'EVENT' then
    if p_action = 'HIDE' then
      update public.campus_events set is_approved = false, is_flagged = true, updated_at = v_now where id = p_target_id;
    elsif p_action = 'RESTORE' then
      update public.campus_events set is_approved = true, is_flagged = false, updated_at = v_now where id = p_target_id;
    elsif p_action = 'DELETE' then
      delete from public.campus_events where id = p_target_id;
    elsif p_action = 'DISMISS' then
      update public.campus_events set is_flagged = false, updated_at = v_now where id = p_target_id;
    else
      return jsonb_build_object('ok', false, 'error', 'Pin actions are not supported for events');
    end if;

  elsif p_target_type = 'LOST_FOUND' then
    if p_action = 'HIDE' then
      update public.lost_found_items set is_hidden = true, updated_at = v_now where id = p_target_id;
    elsif p_action = 'RESTORE' then
      update public.lost_found_items set is_hidden = false, updated_at = v_now where id = p_target_id;
    elsif p_action = 'DELETE' then
      delete from public.lost_found_items where id = p_target_id;
    elsif p_action = 'DISMISS' then
      update public.lost_found_items set report_count = 0, updated_at = v_now where id = p_target_id;
    else
      return jsonb_build_object('ok', false, 'error', 'Pin actions are not supported for lost and found');
    end if;

  else
    return jsonb_build_object('ok', false, 'error', 'Unsupported moderation target');
  end if;

  if p_action in ('HIDE', 'RESTORE', 'DELETE', 'DISMISS') then
    v_status := case when p_action = 'DISMISS' then 'DISMISSED' else 'RESOLVED' end;
    update public.content_reports
       set status = v_status,
           resolution = p_action,
           reviewed_by = public.campusone_caller_email(),
           reviewed_at = v_now
     where target_type = p_target_type
       and target_id = p_target_id
       and status = 'PENDING';
  end if;

  perform public.campusone_audit(
    'admin_moderate_content',
    p_target_type,
    p_target_id,
    jsonb_build_object('action', p_action)
  );
  return jsonb_build_object('ok', true);
end;
$$;

notify pgrst, 'reload schema';


-- Keep inbox delivery aligned with the new AudienceTarget contract used by
-- Android. The previous trigger only understood legacy keys (courses/years),
-- so new courseIds/campuses targets could notify students who cannot see the
-- corresponding notice in their Notice Board.
create or replace function public.campusone_notice_notify()
returns trigger
language plpgsql
security definer
set search_path = pg_catalog, public
as $function$
declare
  v_now bigint := (extract(epoch from now()) * 1000)::bigint;
  v_author_id uuid;
  v_college_id text;
  v_uses_new_audience boolean;
begin
  v_author_id := case
    when new.author_uid ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
      then new.author_uid::uuid
    else new.posted_by
  end;

  select p.college_id
    into v_college_id
    from public.profiles p
   where p.id = v_author_id;

  if v_college_id is null then
    raise exception 'Notice author must have a valid college profile';
  end if;

  v_uses_new_audience := coalesce(new.audience, '{}'::jsonb) ?| array[
    'isEntireUniversity', 'allCampuses', 'campuses',
    'allCourses', 'courseIds', 'allSemesters', 'semesters',
    'allSections', 'sections'
  ];

  insert into public.notifications (
    id, user_id, type, title, body, target_type, target_id, is_read, created_at
  )
  select
    'notice_' || new.id::text || '_' || p.id::text,
    p.id,
    case when coalesce(new.is_official, false) then 'ANNOUNCEMENT' else 'NOTICE' end,
    coalesce(new.title, ''),
    left(coalesce(new.body, ''), 200),
    'NOTICE',
    new.id::text,
    false,
    v_now
  from public.profiles p
  where p.role = 'STUDENT'
    and p.college_id = v_college_id
    and p.id <> v_author_id
    and (
      coalesce(new.section_key, 'global') = 'global'
      or coalesce(new.section_key, '') =
        p.college_id || '_' || p.course_id || '_sem' || p.semester || '_sec' || p.section
    )
    and (
      case when v_uses_new_audience then
        coalesce((new.audience ->> 'isEntireUniversity')::boolean, false)
        or (
          (
            coalesce((new.audience ->> 'allCampuses')::boolean, false)
            or (coalesce(new.audience -> 'campuses', '[]'::jsonb) ? p.college_name)
          )
          and (
            coalesce((new.audience ->> 'allCourses')::boolean, false)
            or (coalesce(new.audience -> 'courseIds', '[]'::jsonb) ? p.course_id)
          )
          and (
            coalesce((new.audience ->> 'allSemesters')::boolean, false)
            or exists (
              select 1
                from jsonb_array_elements_text(coalesce(new.audience -> 'semesters', '[]'::jsonb)) s(value)
               where s.value = p.semester::text
            )
          )
          and (
            coalesce((new.audience ->> 'allSections')::boolean, false)
            or (coalesce(new.audience -> 'sections', '[]'::jsonb) ? upper(p.section))
          )
        )
      else
        (coalesce(jsonb_array_length(new.audience -> 'courses'), 0) = 0
          or (new.audience -> 'courses') ? p.course_id)
        and (coalesce(jsonb_array_length(new.audience -> 'semesters'), 0) = 0
          or (new.audience -> 'semesters') ? p.semester::text)
        and (coalesce(jsonb_array_length(new.audience -> 'years'), 0) = 0
          or (new.audience -> 'years') ? (((p.semester + 1) / 2)::text))
        and (coalesce(jsonb_array_length(new.audience -> 'sections'), 0) = 0
          or (new.audience -> 'sections') ? upper(p.section))
        and (coalesce(jsonb_array_length(new.audience -> 'subjects'), 0) = 0
          or exists (
            select 1
              from public.subjects s
             where s.id in (select jsonb_array_elements_text(new.audience -> 'subjects'))
               and s.section_key = p.college_id || '_' || p.course_id || '_sem' || p.semester || '_sec' || p.section
          ))
        and (coalesce(jsonb_array_length(new.audience -> 'sessions'), 0) = 0
          or (
            nullif(p.academic_session, '') is not null
            and (new.audience -> 'sessions') ? p.academic_session
          ))
      end
    )
  on conflict (id) do nothing;

  return null;
end;
$function$;

notify pgrst, 'reload schema';



-- Self-contained author-college lookup for the replacement notice policy.
create or replace function public.campusone_notice_author_college(p_author_uid text, p_posted_by uuid)
returns text language sql stable security definer set search_path = pg_catalog, public
as $
  select p.college_id from public.profiles p
   where p.id = coalesce(
     case when p_author_uid ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}
-- not by a student profile. The previous permissive feed policy required every
-- notice author to resolve to a profile in the reader's college, which hid all
-- HNBGU_AUTO rows from student Notice Boards while their separate inbox
-- notifications remained visible.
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

          then p_author_uid::uuid else null end,
     p_posted_by
   )
   limit 1;
$;
revoke all on function public.campusone_notice_author_college(text, uuid) from public, anon;
grant execute on function public.campusone_notice_author_college(text, uuid) to authenticated;

-- HNBGU's automated official notices are published by the ingestion service,
-- not by a student profile. The previous permissive feed policy required every
-- notice author to resolve to a profile in the reader's college, which hid all
-- HNBGU_AUTO rows from student Notice Boards while their separate inbox
-- notifications remained visible.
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
