-- CampusOne: audited hold/release, pin/unpin and delete for shared notices and study resources.
alter table public.notices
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
