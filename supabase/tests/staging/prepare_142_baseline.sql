-- Only for the older CampusOne staging schema before the 1.4.2 migrations.
-- Production already has class status and poster policies. Do not run on production.
-- Live Class Board: append-only class status events (cancelled, room changed,
-- delayed), a "current state per slot/date" view, and the MANAGE_CLASS_STATUS
-- permission. Writers are limited to CR / MODERATOR / ADMIN (and owner) who
-- hold the permission, scoped to their own section unless admin/owner.
-- Idempotent: the migrate workflow may re-run every file.

create table if not exists public.class_status_events (
  id uuid primary key default gen_random_uuid(),
  section_key text not null,
  slot_id text not null,
  class_date date not null,
  status text not null check (status in ('CANCELLED', 'ROOM_CHANGED', 'DELAYED')),
  new_room text,
  new_start_time text,
  note text,
  created_by uuid not null references auth.users(id),
  created_by_name text not null default '',
  created_at timestamptz not null default now()
);

-- Keep re-runs idempotent for databases where the table predates this column.
alter table public.class_status_events
  add column if not exists created_by_name text not null default '';

create index if not exists class_status_lookup_idx
  on public.class_status_events (section_key, class_date, slot_id, created_at desc);

create or replace view public.class_status_current
with (security_invoker = true) as
  select distinct on (e.section_key, e.class_date, e.slot_id)
    e.id,
    e.section_key,
    e.slot_id,
    e.class_date,
    e.status,
    e.new_room,
    e.new_start_time,
    e.note,
    e.created_by,
    e.created_at,
    e.created_by_name as created_by_name
  from public.class_status_events e
  order by e.section_key, e.class_date, e.slot_id, e.created_at desc;

alter table public.class_status_events enable row level security;

drop policy if exists "campusone_read_class_status_events" on public.class_status_events;
create policy "campusone_read_class_status_events" on public.class_status_events
  for select to authenticated using (section_key=public.campusone_own_section_key() or public.campusone_is_staff());

drop policy if exists "campusone_insert_class_status_events" on public.class_status_events;
create policy "campusone_insert_class_status_events" on public.class_status_events
  for insert to authenticated
  with check (
    created_by = auth.uid()
    and public.campusone_has_permission('MANAGE_CLASS_STATUS')
    and (
      public.campusone_is_owner()
      or public.campusone_caller_role() in ('ADMIN', 'MODERATOR')
      or section_key = public.campusone_own_section_key()
    )
  );
-- Intentionally no update or delete policy: events are append-only for clients.

revoke all on public.class_status_events from anon, authenticated;
grant select on public.class_status_events to authenticated;
grant insert on public.class_status_events to authenticated;

revoke all on public.class_status_current from anon, authenticated;
grant select on public.class_status_current to authenticated;

-- Permission seed and grants to CR, MODERATOR, ADMIN.
insert into public.admin_permissions (code, description, is_owner_only)
values ('MANAGE_CLASS_STATUS', 'Mark a class instance cancelled, room changed or delayed', false)
on conflict (code) do nothing;

insert into public.role_permissions (role, permission)
select r.role, 'MANAGE_CLASS_STATUS'
from (values ('CR'), ('MODERATOR'), ('ADMIN')) as r(role)
where exists (
  select 1 from public.admin_permissions ap where ap.code = 'MANAGE_CLASS_STATUS'
)
on conflict do nothing;

-- Retention: delete class status events older than 90 days, return rows removed.
create or replace function public.campusone_prune_class_status()
returns integer
language plpgsql
security definer
set search_path = public
as $$
declare
  deleted_count integer;
begin
  delete from public.class_status_events
  where created_at < now() - interval '90 days';
  get diagnostics deleted_count = row_count;
  return deleted_count;
end;
$$;

revoke all on function public.campusone_prune_class_status() from public, anon, authenticated;
grant execute on function public.campusone_prune_class_status() to service_role;

drop policy campusone_staff_write_lost_found_items on public.lost_found_items;
create policy campusone_insert_lost_found_items on public.lost_found_items for insert to authenticated with check (poster_uid=(select auth.uid())::text and not coalesce(is_hidden,false) and not coalesce(is_resolved,false));
create policy campusone_update_own_lost_found_items on public.lost_found_items for update to authenticated using (poster_uid=(select auth.uid())::text or campusone_has_permission('MODERATE_REPORTS')) with check (poster_uid=(select auth.uid())::text or campusone_has_permission('MODERATE_REPORTS'));

