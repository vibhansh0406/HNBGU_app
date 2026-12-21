-- Owner-only security inbox. Events are generated in the source transaction.
create table if not exists public.owner_security_alerts (
  id text primary key,
  kind text not null check (kind in ('NEW_USER','ROLE_REQUEST','AUTO_NOTICE','MODERATOR_CONTENT')),
  title text not null,
  detail text not null,
  target_id text not null,
  created_at bigint not null default (extract(epoch from now()) * 1000)::bigint,
  read_at bigint
);
create index if not exists owner_security_alerts_page_idx on public.owner_security_alerts(created_at desc,id desc);
alter table public.owner_security_alerts enable row level security;
revoke all on public.owner_security_alerts from anon, authenticated;
grant select on public.owner_security_alerts to authenticated;
drop policy if exists owner_security_alerts_read on public.owner_security_alerts;
create policy owner_security_alerts_read on public.owner_security_alerts for select to authenticated
  using (public.campusone_is_owner() and exists (
    select 1 from public.profiles p where p.id=auth.uid() and not p.is_suspended
  ));

create table if not exists public.owner_security_push_queue (
  alert_id text primary key references public.owner_security_alerts(id) on delete cascade,
  attempts integer not null default 0,
  next_at timestamptz not null default now(),
  lease_id uuid,
  lease_until timestamptz,
  state text not null default 'PENDING' check (state in ('PENDING','SENT','FAILED'))
);
alter table public.owner_security_push_queue enable row level security;
revoke all on public.owner_security_push_queue from anon, authenticated;
create index if not exists owner_security_push_due_idx on public.owner_security_push_queue(next_at)
  where state='PENDING';

create or replace function public.owner_security_capture()
returns trigger language plpgsql security definer set search_path = '' as $$
declare
  k text;
  heading text;
  detail_text text;
  target text;
  actor uuid;
  event_id text;
begin
  if tg_table_name = 'profiles' then
    -- A profile may be inserted before onboarding finishes.
    if tg_op = 'UPDATE' and (old.onboarding_completed or not new.onboarding_completed) then return null; end if;
    if new.role = 'SUPER_ADMIN' then return null; end if;
    k := 'NEW_USER'; heading := 'New campus user';
    detail_text := coalesce(nullif(new.full_name,''),'New user');
    target := new.id::text;
  elsif tg_table_name = 'role_requests' then
    if new.status <> 'PENDING' then return null; end if;
    k := 'ROLE_REQUEST'; heading := 'New role request';
    detail_text := 'Requested role: ' || left(new.requested_role,30);
    target := new.id::text;
  elsif tg_table_name = 'notices' then
    target := new.id::text;
    if new.source_origin = 'HNBGU_AUTO' and new.author_uid = 'hnbgu-official-source' and auth.role() = 'service_role' then
      k := 'AUTO_NOTICE'; heading := 'Automatic notice published';
      detail_text := left(new.title,160);
    else
      select p.id into actor from public.profiles p
       where p.id = auth.uid() and p.role='MODERATOR' and p.is_moderator_approved and not p.is_suspended;
      if actor is null then return null; end if;
      k := 'MODERATOR_CONTENT'; heading := 'Moderator published a notice';
      detail_text := left(new.title,160);
    end if;
  elsif tg_table_name = 'study_resources' then
    select p.id into actor from public.profiles p
     where p.id=auth.uid() and p.id::text=new.uploader_uid and p.role='MODERATOR'
       and p.is_moderator_approved and not p.is_suspended;
    if actor is null then return null; end if;
    k := 'MODERATOR_CONTENT'; heading := 'Moderator added a study resource';
    detail_text := left(new.title,160); target := new.id::text;
  elsif tg_table_name in ('campus_events','assignments') then
    select p.id into actor from public.profiles p where p.id=auth.uid() and p.role='MODERATOR'
      and p.is_moderator_approved and not p.is_suspended;
    if actor is null then return null; end if;
    k := 'MODERATOR_CONTENT'; heading := 'Moderator added campus content';
    detail_text := left(new.title,160); target := new.id::text;
  else return null;
  end if;
  event_id := tg_table_name || ':' || k || ':' || target;
  insert into public.owner_security_alerts(id,kind,title,detail,target_id)
  values(event_id,k,heading,coalesce(detail_text,''),target)
  on conflict(id) do nothing;
  if found then
    insert into public.owner_security_push_queue(alert_id) values(event_id) on conflict do nothing;
  end if;
  return null;
end;
$$;
revoke all on function public.owner_security_capture() from public, anon, authenticated;
drop trigger if exists owner_security_capture on public.profiles;
create trigger owner_security_capture after insert or update of onboarding_completed on public.profiles
 for each row execute function public.owner_security_capture();
drop trigger if exists owner_security_capture on public.role_requests;
create trigger owner_security_capture after insert on public.role_requests
 for each row execute function public.owner_security_capture();
drop trigger if exists owner_security_capture on public.notices;
create trigger owner_security_capture after insert on public.notices
 for each row execute function public.owner_security_capture();
drop trigger if exists owner_security_capture on public.study_resources;
create trigger owner_security_capture after insert on public.study_resources
 for each row execute function public.owner_security_capture();
drop trigger if exists owner_security_capture on public.campus_events;
create trigger owner_security_capture after insert on public.campus_events
 for each row execute function public.owner_security_capture();
drop trigger if exists owner_security_capture on public.assignments;
create trigger owner_security_capture after insert on public.assignments
 for each row execute function public.owner_security_capture();

create or replace function public.owner_security_mark_read(p_id text)
returns boolean language plpgsql security definer set search_path = '' as $$
begin
  if not coalesce(public.campusone_is_owner(),false) or not exists (
    select 1 from public.profiles where id=auth.uid() and not is_suspended
  ) then raise exception 'Owner access required' using errcode='42501'; end if;
  update public.owner_security_alerts set read_at=coalesce(read_at,(extract(epoch from now())*1000)::bigint)
   where id=p_id;
  return found;
end;
$$;
revoke all on function public.owner_security_mark_read(text) from public, anon, service_role;
grant execute on function public.owner_security_mark_read(text) to authenticated;

create or replace function public.owner_security_claim(p_limit integer default 20)
returns table(alert_id text, lease uuid, title text, owner_id uuid)
language sql security definer set search_path = '' as $$
  with due as (
    select q.alert_id from public.owner_security_push_queue q
    where q.state='PENDING' and q.next_at<=now() and (q.lease_until is null or q.lease_until<now())
      and q.attempts<8
    order by q.next_at,q.alert_id for update skip locked limit greatest(1,least(coalesce(p_limit,20),50))
  ), claimed as (
    update public.owner_security_push_queue q
    set lease_id=gen_random_uuid(),lease_until=now()+interval '10 minutes',attempts=q.attempts+1
    from due where q.alert_id=due.alert_id returning q.alert_id,q.lease_id
  )
  select c.alert_id,c.lease_id,a.title,'b2b52ade-0fcc-4e1d-9c39-ca284789c960'::uuid
  from claimed c join public.owner_security_alerts a on a.id=c.alert_id
  where exists(select 1 from public.profiles p where p.id='b2b52ade-0fcc-4e1d-9c39-ca284789c960'::uuid and not p.is_suspended);
$$;
create or replace function public.owner_security_finish(p_id text,p_lease uuid,p_sent boolean)
returns void language sql security definer set search_path = '' as $$
  update public.owner_security_push_queue
  set state=case when p_sent then 'SENT' when attempts>=8 then 'FAILED' else 'PENDING' end,
      next_at=now()+make_interval(mins => least(60, 2*attempts*attempts)),
      lease_id=null,lease_until=null
  where alert_id=p_id and lease_id=p_lease;
$$;
revoke all on function public.owner_security_claim(integer), public.owner_security_finish(text,uuid,boolean)
 from public, anon, authenticated;
grant execute on function public.owner_security_claim(integer), public.owner_security_finish(text,uuid,boolean)
 to service_role;
notify pgrst, 'reload schema';

create or replace function public.owner_security_page(p_before bigint default null,p_id text default null)
returns jsonb language plpgsql stable security invoker set search_path = '' as $$
declare result jsonb;
begin
  if not coalesce(public.campusone_is_owner(),false) or not exists (
    select 1 from public.profiles where id=auth.uid() and not is_suspended
  ) then raise exception 'Owner access required' using errcode='42501'; end if;
  if (p_before is null) <> (p_id is null) then
    raise exception 'Invalid cursor' using errcode='22023'; end if;
  with candidates as (
    select id,kind,title,detail,target_id,created_at,read_at
    from public.owner_security_alerts
    where p_before is null or (created_at,id)<(p_before,p_id)
    order by created_at desc,id desc limit 51
  ), page as (select * from candidates order by created_at desc,id desc limit 50)
  select jsonb_build_object(
    'rows',coalesce((select jsonb_agg(to_jsonb(p) order by created_at desc,id desc) from page p),'[]'::jsonb),
    'more',(select count(*)>50 from candidates)
  ) into result;
  return result;
end;
$$;
revoke all on function public.owner_security_page(bigint,text) from public,anon,service_role;
grant execute on function public.owner_security_page(bigint,text) to authenticated;
notify pgrst, 'reload schema';
