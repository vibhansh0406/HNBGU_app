-- One board receipt per account and notice. Marking unread is a personal
-- reminder, never a request to re-arm the phone alert.
create index if not exists campusone_notice_inbox_target
  on public.notifications(target_id, user_id) where target_type = 'NOTICE';

grant delete on public.notice_reads to authenticated;
drop policy if exists notice_reads_delete_own on public.notice_reads;
create policy notice_reads_delete_own on public.notice_reads for delete
  to authenticated using (user_id = (select auth.uid()));

create or replace function public.campusone_read_to_inbox()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
  update public.notifications
     set is_read = true
   where user_id = new.user_id and target_type = 'NOTICE'
     and target_id = new.notice_id::text and not is_read;
  return null;
end;
$$;

create or replace function public.campusone_inbox_to_read()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
  if new.target_id !~* '^[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}$' then
    return null;
  end if;
  insert into public.notice_reads(notice_id, user_id)
    select n.id, s.id from public.notices n join public.students s on s.id = new.user_id
    where n.id = new.target_id::uuid
    on conflict (notice_id, user_id) do nothing;
  return null;
end;
$$;

create or replace function public.campusone_inherit_read()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
  if new.target_id ~* '^[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}$' then
    new.is_read := exists (
      select from public.notice_reads
       where user_id = new.user_id and notice_id = new.target_id::uuid
    );
  end if;
  return new;
end;
$$;

revoke all on function public.campusone_read_to_inbox(), public.campusone_inbox_to_read(),
  public.campusone_inherit_read() from public, anon, authenticated;

-- Reconcile existing evidence once. Never infer per-student state from notices.is_read.
insert into public.notice_reads(notice_id, user_id)
select distinct n.id, i.user_id
from public.notifications i join public.notices n on n.id::text = i.target_id
join public.students s on s.id = i.user_id
where i.target_type = 'NOTICE' and i.is_read
on conflict (notice_id, user_id) do nothing;

update public.notifications i set is_read = true
from public.notice_reads r
where i.target_type = 'NOTICE' and not i.is_read
  and r.user_id = i.user_id and r.notice_id::text = i.target_id;

create trigger campusone_board_read after insert on public.notice_reads
  for each row execute function public.campusone_read_to_inbox();
create trigger campusone_inbox_read after update of is_read on public.notifications
  for each row when (new.target_type = 'NOTICE' and new.is_read and not old.is_read)
  execute function public.campusone_inbox_to_read();
create trigger campusone_inbox_arrival before insert on public.notifications
  for each row when (new.target_type = 'NOTICE' and not new.is_read)
  execute function public.campusone_inherit_read();
