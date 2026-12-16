begin;

-- Extend the shared campus directory without discarding legacy fields.
alter table public.directory_contacts
  add column if not exists department text not null default '',
  add column if not exists designation text not null default '',
  add column if not exists office_location text not null default '',
  add column if not exists office_hours text not null default '',
  add column if not exists is_emergency_or_important boolean not null default false,
  add column if not exists sort_priority integer not null default 100,
  add column if not exists is_verified boolean not null default false,
  add column if not exists source_url text not null default '';

update public.directory_contacts
   set designation = coalesce(nullif(designation, ''), nullif(role, ''), ''),
       office_location = coalesce(nullif(office_location, ''), nullif(location, ''), ''),
       is_verified = is_verified or coalesce(nullif(trim(phone), ''), nullif(trim(email), '')) is not null,
       sort_priority = case
         when is_emergency_or_important and coalesce(nullif(trim(phone), ''), '') <> '' then 10
         when coalesce(nullif(trim(phone), ''), '') <> '' then 20
         else 100
       end;

alter table public.directory_contacts
  add constraint directory_contacts_sort_priority_range
  check (sort_priority between 0 and 1000);

create index if not exists directory_contacts_priority_idx
  on public.directory_contacts (college_id, sort_priority, category, name);

-- Explicit capability for directory management. Keep role assignment, platform
-- settings and audit logs owner-only; Super Admin gets every non-owner capability.
insert into public.admin_permissions (code, description, is_owner_only)
values ('MANAGE_DIRECTORY', 'Publish, edit and delete campus directory contacts', false)
on conflict (code) do update
set description = excluded.description,
    is_owner_only = false;

insert into public.role_permissions (role, permission)
select 'ADMIN', 'MANAGE_DIRECTORY'
where not exists (
  select 1 from public.role_permissions
   where role = 'ADMIN' and permission = 'MANAGE_DIRECTORY'
);

insert into public.role_permissions (role, permission)
select 'SUPER_ADMIN', p.code
  from public.admin_permissions p
 where p.is_owner_only = false
on conflict (role, permission) do nothing;

-- Directory writes must use the explicit capability, not a role-name shortcut.
drop policy if exists campusone_manage_directory_insert on public.directory_contacts;
drop policy if exists campusone_manage_directory_update on public.directory_contacts;
drop policy if exists campusone_manage_directory_delete on public.directory_contacts;

create policy campusone_manage_directory_insert
  on public.directory_contacts
  for insert to authenticated
  with check (public.campusone_has_permission('MANAGE_DIRECTORY'));

create policy campusone_manage_directory_update
  on public.directory_contacts
  for update to authenticated
  using (public.campusone_has_permission('MANAGE_DIRECTORY'))
  with check (public.campusone_has_permission('MANAGE_DIRECTORY'));

create policy campusone_manage_directory_delete
  on public.directory_contacts
  for delete to authenticated
  using (public.campusone_has_permission('MANAGE_DIRECTORY'));

grant select, insert, update, delete on public.directory_contacts to authenticated;

-- Server-checked delete. The tombstone preserves deletion across offline devices.
create or replace function public.campusone_delete_directory_contact(p_contact_id text)
returns jsonb
language plpgsql
security definer
set search_path = public
as $function$
declare
  v_college_id text;
  v_deleted_at bigint := (extract(epoch from now()) * 1000)::bigint;
begin
  if not public.campusone_has_permission('MANAGE_DIRECTORY') then
    perform public.campusone_audit(
      'directory_contact_delete',
      'DIRECTORY_CONTACT',
      coalesce(p_contact_id, ''),
      '{}'::jsonb,
      'DENIED'
    );
    raise exception using errcode = '42501', message = 'Directory management permission required';
  end if;

  select college_id into v_college_id
    from public.directory_contacts
   where id = p_contact_id
   for update;

  if not found then
    raise exception using errcode = 'P0002', message = 'Directory contact not found';
  end if;

  delete from public.directory_contacts where id = p_contact_id;

  insert into public.campusone_content_tombstones (
    target_type, target_id, section_key, college_id, deleted_at, deleted_by
  )
  values (
    'DIRECTORY_CONTACT', p_contact_id, null, v_college_id, v_deleted_at, auth.uid()
  )
  on conflict (target_type, target_id) do update
    set section_key = excluded.section_key,
        college_id = excluded.college_id,
        deleted_at = excluded.deleted_at,
        deleted_by = excluded.deleted_by;

  perform public.campusone_audit(
    'directory_contact_delete',
    'DIRECTORY_CONTACT',
    p_contact_id,
    jsonb_build_object('college_id', v_college_id)
  );

  return jsonb_build_object('ok', true);
end;
$function$;

revoke all on function public.campusone_delete_directory_contact(text) from public, anon;
grant execute on function public.campusone_delete_directory_contact(text) to authenticated, service_role;

-- Community is retired from CampusOne. Preserve the data and schema for audit
-- safety, but remove every authenticated/anonymous API path and all client RLS
-- policies. The service role retains backend maintenance access only.
drop policy if exists community_posts_admin on public.community_posts;
drop policy if exists community_posts_delete_own on public.community_posts;
drop policy if exists community_posts_insert on public.community_posts;
drop policy if exists community_posts_read on public.community_posts;
drop policy if exists community_posts_update_own on public.community_posts;

drop policy if exists community_comments_admin on public.community_comments;
drop policy if exists community_comments_delete_own on public.community_comments;
drop policy if exists community_comments_insert on public.community_comments;
drop policy if exists community_comments_read on public.community_comments;
drop policy if exists community_comments_update_own on public.community_comments;

drop policy if exists community_likes_delete_own on public.community_likes;
drop policy if exists community_likes_insert_own on public.community_likes;
drop policy if exists community_likes_read on public.community_likes;

revoke all on public.community_posts, public.community_comments, public.community_likes
  from public, anon, authenticated;
grant all on public.community_posts, public.community_comments, public.community_likes
  to service_role;

revoke all on function public.admin_moderate_community(text, text, text)
  from public, anon, authenticated;
grant execute on function public.admin_moderate_community(text, text, text)
  to service_role;

notify pgrst, 'reload schema';
commit;
