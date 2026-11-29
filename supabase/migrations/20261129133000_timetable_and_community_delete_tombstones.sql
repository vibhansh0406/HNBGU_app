-- CampusOne shared-content publishing, permission-scoped moderation deletes and offline tombstones.

create table if not exists public.campusone_content_tombstones (
  target_type text not null,
  target_id text not null,
  section_key text,
  college_id text,
  deleted_at bigint not null,
  deleted_by uuid,
  primary key (target_type, target_id)
);
create index if not exists campusone_content_tombstones_scope_idx
  on public.campusone_content_tombstones (college_id, section_key, deleted_at desc);
alter table public.campusone_content_tombstones enable row level security;
revoke all on public.campusone_content_tombstones from anon, authenticated;

create or replace function public.campusone_can_manage_section(p_section_key text, p_permission text)
returns boolean
language sql stable security definer set search_path = public
as $$
  select public.campusone_is_owner()
      or public.campusone_caller_role() = 'ADMIN'
      or (
        public.campusone_caller_role() = 'MODERATOR'
        and public.campusone_has_permission(p_permission)
        and exists (
          select 1 from public.profiles p
           where p.id = auth.uid()
             and left(coalesce(p_section_key, ''), length(p.college_id) + 1) = p.college_id || '_'
        )
      );
$$;

create or replace function public.campusone_can_manage_college(p_college_id text, p_permission text)
returns boolean
language sql stable security definer set search_path = public
as $$
  select public.campusone_is_owner()
      or public.campusone_caller_role() = 'ADMIN'
      or (
        public.campusone_caller_role() = 'MODERATOR'
        and public.campusone_has_permission(p_permission)
        and exists (
          select 1 from public.profiles p
           where p.id = auth.uid() and p.college_id = p_college_id
        )
      );
$$;

revoke all on function public.campusone_can_manage_section(text, text) from public, anon;
revoke all on function public.campusone_can_manage_college(text, text) from public, anon;
grant execute on function public.campusone_can_manage_section(text, text) to authenticated;
grant execute on function public.campusone_can_manage_college(text, text) to authenticated;

-- Re-publishing an ID clears its old marker. A subject that is deliberately
-- unenrolled is not a re-publication and must retain its delete marker.
create or replace function public.campusone_clear_content_tombstone()
returns trigger language plpgsql security definer set search_path = public
as $$
begin
  if tg_argv[0] = 'SUBJECT' then
    if not coalesce(new.is_enrolled, false) then
      return new;
    end if;
  end if;
  delete from public.campusone_content_tombstones
   where target_type = tg_argv[0] and target_id = new.id;
  return new;
end;
$$;

drop trigger if exists campusone_clear_assignment_tombstone on public.assignments;
create trigger campusone_clear_assignment_tombstone after insert or update on public.assignments
for each row execute function public.campusone_clear_content_tombstone('ASSIGNMENT');
drop trigger if exists campusone_clear_exam_tombstone on public.exams;
create trigger campusone_clear_exam_tombstone after insert or update on public.exams
for each row execute function public.campusone_clear_content_tombstone('EXAM');
drop trigger if exists campusone_clear_syllabus_tombstone on public.syllabus_topics;
create trigger campusone_clear_syllabus_tombstone after insert or update on public.syllabus_topics
for each row execute function public.campusone_clear_content_tombstone('SYLLABUS_TOPIC');
drop trigger if exists campusone_clear_resource_tombstone on public.study_resources;
create trigger campusone_clear_resource_tombstone after insert or update on public.study_resources
for each row execute function public.campusone_clear_content_tombstone('RESOURCE');
drop trigger if exists campusone_clear_club_tombstone on public.clubs;
create trigger campusone_clear_club_tombstone after insert or update on public.clubs
for each row execute function public.campusone_clear_content_tombstone('CLUB');
drop trigger if exists campusone_clear_event_tombstone on public.campus_events;
create trigger campusone_clear_event_tombstone after insert or update on public.campus_events
for each row execute function public.campusone_clear_content_tombstone('EVENT');
drop trigger if exists campusone_clear_directory_tombstone on public.directory_contacts;
create trigger campusone_clear_directory_tombstone after insert or update on public.directory_contacts
for each row execute function public.campusone_clear_content_tombstone('DIRECTORY_CONTACT');
drop trigger if exists campusone_clear_subject_tombstone on public.subjects;
create trigger campusone_clear_subject_tombstone after insert or update on public.subjects
for each row execute function public.campusone_clear_content_tombstone('SUBJECT');
drop trigger if exists campusone_clear_notice_tombstone on public.notices;
create trigger campusone_clear_notice_tombstone after insert or update on public.notices
for each row execute function public.campusone_clear_content_tombstone('NOTICE');
drop trigger if exists campusone_clear_lost_found_tombstone on public.lost_found_items;
create trigger campusone_clear_lost_found_tombstone after insert or update on public.lost_found_items
for each row execute function public.campusone_clear_content_tombstone('LOST_FOUND');

create or replace function public.campusone_list_deleted_content(p_section_key text, p_college_id text)
returns table(target_type text, target_id text)
language sql stable security definer set search_path = public
as $$
  select t.target_type, t.target_id
    from public.campusone_content_tombstones t
   where auth.uid() is not null
     and exists (
       select 1 from public.profiles p
        where p.id = auth.uid() and p.college_id = p_college_id
     )
     and (
       p_section_key = 'global'
       or left(coalesce(p_section_key, ''), length(p_college_id) + 1) = p_college_id || '_'
     )
     and (
       t.college_id = p_college_id
       or t.section_key = p_section_key
       or (p_section_key = 'global' and t.section_key = 'global')
     );
$$;
revoke all on function public.campusone_list_deleted_content(text, text) from public, anon;
grant execute on function public.campusone_list_deleted_content(text, text) to authenticated;

create or replace function public.admin_moderate_content(
  p_target_type text,
  p_target_id text,
  p_action text
)
returns jsonb
language plpgsql security definer set search_path = public
as $$
declare
  v_now bigint := (extract(epoch from now()) * 1000)::bigint;
  v_status text;
  v_section_key text;
  v_college_id text;
  v_profile_college text;
  v_is_official boolean := false;
  v_exists boolean := true;
  v_rows integer := 0;
  v_role text := public.campusone_caller_role();
begin
  if not public.campusone_has_permission('MODERATE_REPORTS') then
    perform public.campusone_audit('admin_moderate_content', p_target_type, p_target_id,
      jsonb_build_object('action', p_action), 'DENIED');
    return jsonb_build_object('ok', false, 'error', 'Missing MODERATE_REPORTS permission');
  end if;
  if p_action not in ('HIDE', 'RESTORE', 'DELETE', 'DISMISS') then
    return jsonb_build_object('ok', false, 'error', 'Unknown action');
  end if;

  if p_action = 'DELETE' then
    select p.college_id into v_profile_college from public.profiles p where p.id = auth.uid();

    -- Require the module-specific permission in addition to moderation access.
    if p_target_type in ('ASSIGNMENT', 'EXAM', 'SYLLABUS_TOPIC')
       and not public.campusone_has_permission('MANAGE_ASSIGNMENTS') then
      return jsonb_build_object('ok', false, 'error', 'Missing MANAGE_ASSIGNMENTS permission');
    elsif p_target_type in ('SUBJECT', 'TIMETABLE_SLOT')
       and not public.campusone_has_permission('MANAGE_TIMETABLE') then
      return jsonb_build_object('ok', false, 'error', 'Missing MANAGE_TIMETABLE permission');
    elsif p_target_type in ('CLUB', 'EVENT')
       and not public.campusone_has_permission('MANAGE_EVENTS') then
      return jsonb_build_object('ok', false, 'error', 'Missing MANAGE_EVENTS permission');
    elsif p_target_type = 'DIRECTORY_CONTACT'
       and not (public.campusone_is_owner() or v_role = 'ADMIN') then
      return jsonb_build_object('ok', false, 'error', 'Only an Admin can delete directory contacts');
    end if;

    if p_target_type = 'ASSIGNMENT' then
      select section_key into v_section_key from public.assignments where id = p_target_id;
      v_exists := found;
    elsif p_target_type = 'EXAM' then
      select section_key into v_section_key from public.exams where id = p_target_id;
      v_exists := found;
    elsif p_target_type = 'SYLLABUS_TOPIC' then
      select section_key into v_section_key from public.syllabus_topics where id = p_target_id;
      v_exists := found;
    elsif p_target_type = 'SUBJECT' then
      select section_key into v_section_key from public.subjects where id = p_target_id;
      v_exists := found;
    elsif p_target_type = 'TIMETABLE_SLOT' then
      select section_key into v_section_key from public.timetable_slots where id = p_target_id;
      v_exists := found;
    elsif p_target_type = 'RESOURCE' then
      select section_key into v_section_key from public.study_resources where id = p_target_id;
      v_exists := found;
    elsif p_target_type = 'CLUB' then
      select college_id into v_college_id from public.clubs where id = p_target_id;
      v_exists := found;
    elsif p_target_type = 'EVENT' then
      select college_id into v_college_id from public.campus_events where id = p_target_id;
      v_exists := found;
    elsif p_target_type = 'DIRECTORY_CONTACT' then
      select college_id into v_college_id from public.directory_contacts where id = p_target_id;
      v_exists := found;
    elsif p_target_type = 'LOST_FOUND' then
      select college_id into v_college_id from public.lost_found_items where id = p_target_id;
      v_exists := found;
    elsif p_target_type = 'NOTICE' then
      select section_key, is_official into v_section_key, v_is_official
        from public.notices where id = p_target_id;
      v_exists := found;
    else
      return jsonb_build_object('ok', false, 'error', 'Unsupported delete target');
    end if;

    if v_role = 'MODERATOR' and not public.campusone_is_owner() then
      if coalesce(v_profile_college, '') = '' then
        return jsonb_build_object('ok', false, 'error', 'Moderator college scope is missing');
      end if;
      if v_exists and v_section_key is not null then
        if p_target_type = 'NOTICE' then
          if v_is_official or not (
            v_section_key = 'global'
            or left(v_section_key, length(v_profile_college) + 1) = v_profile_college || '_'
          ) then
            return jsonb_build_object('ok', false, 'error', 'Notice is outside moderator scope or is official');
          end if;
        elsif v_section_key = 'global'
          or left(v_section_key, length(v_profile_college) + 1) <> v_profile_college || '_' then
          return jsonb_build_object('ok', false, 'error', 'Content is outside moderator college scope');
        end if;
      elsif v_exists and v_college_id is not null and v_college_id <> v_profile_college then
        return jsonb_build_object('ok', false, 'error', 'Content is outside moderator college scope');
      end if;
    end if;

    -- Missing rows are allowed only through the permission-checked moderation RPC:
    -- these can be stale local-only records from app versions before cloud publishing.
    if not v_exists then
      v_section_key := null;
      v_college_id := v_profile_college;
    end if;

    if p_target_type = 'SUBJECT' then
      update public.subjects set is_enrolled = false, updated_at = v_now where id = p_target_id;
    elsif p_target_type = 'TIMETABLE_SLOT' then
      delete from public.timetable_slots where id = p_target_id;
    elsif p_target_type = 'ASSIGNMENT' then
      delete from public.assignments where id = p_target_id;
    elsif p_target_type = 'EXAM' then
      delete from public.exams where id = p_target_id;
    elsif p_target_type = 'SYLLABUS_TOPIC' then
      delete from public.syllabus_topics where id = p_target_id;
    elsif p_target_type = 'RESOURCE' then
      delete from public.study_resources where id = p_target_id;
    elsif p_target_type = 'CLUB' then
      delete from public.clubs where id = p_target_id;
    elsif p_target_type = 'EVENT' then
      delete from public.campus_events where id = p_target_id;
    elsif p_target_type = 'DIRECTORY_CONTACT' then
      delete from public.directory_contacts where id = p_target_id;
    elsif p_target_type = 'LOST_FOUND' then
      delete from public.lost_found_items where id = p_target_id;
    elsif p_target_type = 'NOTICE' then
      delete from public.notices where id = p_target_id;
    end if;

    get diagnostics v_rows = row_count;
    if v_exists and v_rows = 0 then
      return jsonb_build_object('ok', false, 'error', 'Content changed before deletion; refresh and retry');
    end if;

    insert into public.campusone_content_tombstones
      (target_type, target_id, section_key, college_id, deleted_at, deleted_by)
    values (p_target_type, p_target_id, v_section_key, v_college_id, v_now, auth.uid())
    on conflict (target_type, target_id) do update
      set section_key = excluded.section_key,
          college_id = excluded.college_id,
          deleted_at = excluded.deleted_at,
          deleted_by = excluded.deleted_by;

  else
    if p_target_type = 'RESOURCE' then
      if p_action = 'HIDE' then
        update public.study_resources set is_hidden = true, is_flagged = false, updated_at = v_now where id = p_target_id;
      elsif p_action = 'RESTORE' then
        update public.study_resources set is_hidden = false, is_flagged = false, updated_at = v_now where id = p_target_id;
      else
        update public.study_resources set report_count = 0, is_flagged = false, updated_at = v_now where id = p_target_id;
      end if;
    elsif p_target_type = 'CLUB' then
      if p_action = 'HIDE' then
        update public.clubs set is_approved = false, is_flagged = true, updated_at = v_now where id = p_target_id;
      elsif p_action = 'RESTORE' then
        update public.clubs set is_approved = true, is_flagged = false, updated_at = v_now where id = p_target_id;
      else
        update public.clubs set is_flagged = false, updated_at = v_now where id = p_target_id;
      end if;
    elsif p_target_type = 'EVENT' then
      if p_action = 'HIDE' then
        update public.campus_events set is_approved = false, is_flagged = true, updated_at = v_now where id = p_target_id;
      elsif p_action = 'RESTORE' then
        update public.campus_events set is_approved = true, is_flagged = false, updated_at = v_now where id = p_target_id;
      else
        update public.campus_events set report_count = 0, is_flagged = false, updated_at = v_now where id = p_target_id;
      end if;
    elsif p_target_type = 'LOST_FOUND' then
      if p_action = 'HIDE' then
        update public.lost_found_items set is_hidden = true, updated_at = v_now where id = p_target_id;
      elsif p_action = 'RESTORE' then
        update public.lost_found_items set is_hidden = false, updated_at = v_now where id = p_target_id;
      else
        update public.lost_found_items set report_count = 0, updated_at = v_now where id = p_target_id;
      end if;
    elsif p_target_type = 'NOTICE' then
      return jsonb_build_object('ok', false, 'error', 'Only DELETE is supported for notices');
    else
      return jsonb_build_object('ok', false, 'error', 'Unsupported moderation target');
    end if;
  end if;

  v_status := case when p_action = 'DISMISS' then 'DISMISSED' else 'RESOLVED' end;
  update public.content_reports
     set status = v_status, resolution = p_action,
         reviewed_by = public.campusone_caller_email(), reviewed_at = v_now
   where target_type = p_target_type and target_id = p_target_id and status = 'PENDING';

  perform public.campusone_audit('admin_moderate_content', p_target_type, p_target_id,
    jsonb_build_object('action', p_action));
  return jsonb_build_object('ok', true);
end;
$$;

-- Authenticated writes are restricted to admin/owner, or an assigned moderator
-- scoped to their own college/section. Deletes continue through the moderation RPC.
grant insert, update on public.assignments, public.exams, public.syllabus_topics, public.subjects to authenticated;
grant insert, update on public.clubs, public.campus_events, public.directory_contacts to authenticated;

drop policy if exists campusone_manage_assignments_insert on public.assignments;
create policy campusone_manage_assignments_insert on public.assignments
  for insert to authenticated with check (public.campusone_can_manage_section(section_key, 'MANAGE_ASSIGNMENTS'));
drop policy if exists campusone_manage_assignments_update on public.assignments;
create policy campusone_manage_assignments_update on public.assignments
  for update to authenticated using (public.campusone_can_manage_section(section_key, 'MANAGE_ASSIGNMENTS'))
  with check (public.campusone_can_manage_section(section_key, 'MANAGE_ASSIGNMENTS'));

drop policy if exists campusone_manage_exams_insert on public.exams;
create policy campusone_manage_exams_insert on public.exams
  for insert to authenticated with check (public.campusone_can_manage_section(section_key, 'MANAGE_ASSIGNMENTS'));
drop policy if exists campusone_manage_exams_update on public.exams;
create policy campusone_manage_exams_update on public.exams
  for update to authenticated using (public.campusone_can_manage_section(section_key, 'MANAGE_ASSIGNMENTS'))
  with check (public.campusone_can_manage_section(section_key, 'MANAGE_ASSIGNMENTS'));

drop policy if exists campusone_manage_syllabus_insert on public.syllabus_topics;
create policy campusone_manage_syllabus_insert on public.syllabus_topics
  for insert to authenticated with check (public.campusone_can_manage_section(section_key, 'MANAGE_ASSIGNMENTS'));
drop policy if exists campusone_manage_syllabus_update on public.syllabus_topics;
create policy campusone_manage_syllabus_update on public.syllabus_topics
  for update to authenticated using (public.campusone_can_manage_section(section_key, 'MANAGE_ASSIGNMENTS'))
  with check (public.campusone_can_manage_section(section_key, 'MANAGE_ASSIGNMENTS'));

drop policy if exists campusone_manage_subjects_insert on public.subjects;
create policy campusone_manage_subjects_insert on public.subjects
  for insert to authenticated with check (public.campusone_can_manage_section(section_key, 'MANAGE_TIMETABLE'));
drop policy if exists campusone_manage_subjects_update on public.subjects;
create policy campusone_manage_subjects_update on public.subjects
  for update to authenticated using (public.campusone_can_manage_section(section_key, 'MANAGE_TIMETABLE'))
  with check (public.campusone_can_manage_section(section_key, 'MANAGE_TIMETABLE'));

drop policy if exists campusone_manage_clubs_insert on public.clubs;
create policy campusone_manage_clubs_insert on public.clubs
  for insert to authenticated with check (public.campusone_can_manage_college(college_id, 'MANAGE_EVENTS'));
drop policy if exists campusone_manage_clubs_update on public.clubs;
create policy campusone_manage_clubs_update on public.clubs
  for update to authenticated using (public.campusone_can_manage_college(college_id, 'MANAGE_EVENTS'))
  with check (public.campusone_can_manage_college(college_id, 'MANAGE_EVENTS'));

drop policy if exists campusone_manage_events_insert on public.campus_events;
create policy campusone_manage_events_insert on public.campus_events
  for insert to authenticated with check (public.campusone_can_manage_college(college_id, 'MANAGE_EVENTS'));
drop policy if exists campusone_manage_events_update on public.campus_events;
create policy campusone_manage_events_update on public.campus_events
  for update to authenticated using (public.campusone_can_manage_college(college_id, 'MANAGE_EVENTS'))
  with check (public.campusone_can_manage_college(college_id, 'MANAGE_EVENTS'));

drop policy if exists campusone_manage_directory_insert on public.directory_contacts;
create policy campusone_manage_directory_insert on public.directory_contacts
  for insert to authenticated with check (public.campusone_is_owner() or public.campusone_caller_role() = 'ADMIN');
drop policy if exists campusone_manage_directory_update on public.directory_contacts;
create policy campusone_manage_directory_update on public.directory_contacts
  for update to authenticated using (public.campusone_is_owner() or public.campusone_caller_role() = 'ADMIN')
  with check (public.campusone_is_owner() or public.campusone_caller_role() = 'ADMIN');

revoke all on function public.admin_moderate_content(text, text, text) from public, anon;
grant execute on function public.admin_moderate_content(text, text, text) to authenticated;


-- A deleted imported/manual timetable slot must be removed from offline Room caches too.
drop trigger if exists campusone_clear_timetable_slot_tombstone on public.timetable_slots;
create trigger campusone_clear_timetable_slot_tombstone
after insert or update on public.timetable_slots
for each row execute function public.campusone_clear_content_tombstone('TIMETABLE_SLOT');

-- Record community deletes made by the post/comment owner so other devices can clear stale feed rows.
create or replace function public.campusone_record_community_delete_tombstone()
returns trigger
language plpgsql security definer set search_path = public
as $$
declare
  v_type text;
  v_college text;
begin
  if tg_table_name = 'community_posts' then
    v_type := 'COMMUNITY_POST';
    v_college := old.college_id;
  else
    v_type := 'COMMUNITY_COMMENT';
    select p.college_id into v_college
      from public.community_posts p
     where p.id = old.post_id;
  end if;

  insert into public.campusone_content_tombstones
    (target_type, target_id, section_key, college_id, deleted_at, deleted_by)
  values
    (v_type, old.id, null, v_college, (extract(epoch from now()) * 1000)::bigint, auth.uid())
  on conflict (target_type, target_id) do update
    set college_id = excluded.college_id,
        deleted_at = excluded.deleted_at,
        deleted_by = excluded.deleted_by;
  return old;
end;
$$;

do $campusone$
begin
  if to_regclass('public.community_posts') is not null then
    execute 'drop trigger if exists campusone_record_community_post_delete on public.community_posts';
    execute 'create trigger campusone_record_community_post_delete after delete on public.community_posts for each row execute function public.campusone_record_community_delete_tombstone()';
    execute 'drop trigger if exists campusone_clear_community_post_tombstone on public.community_posts';
    execute 'create trigger campusone_clear_community_post_tombstone after insert or update on public.community_posts for each row execute function public.campusone_clear_content_tombstone(''COMMUNITY_POST'')';
  end if;
  if to_regclass('public.community_comments') is not null then
    execute 'drop trigger if exists campusone_record_community_comment_delete on public.community_comments';
    execute 'create trigger campusone_record_community_comment_delete after delete on public.community_comments for each row execute function public.campusone_record_community_delete_tombstone()';
    execute 'drop trigger if exists campusone_clear_community_comment_tombstone on public.community_comments';
    execute 'create trigger campusone_clear_community_comment_tombstone after insert or update on public.community_comments for each row execute function public.campusone_clear_content_tombstone(''COMMUNITY_COMMENT'')';
  end if;
end;
$campusone$;

