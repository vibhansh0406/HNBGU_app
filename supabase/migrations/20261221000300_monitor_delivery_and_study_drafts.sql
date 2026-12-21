-- Keep monitor retries separate from owner security alerts.
alter table public.hnbgu_notification_outbox
  add column if not exists next_attempt_at timestamptz not null default now(),
  add column if not exists lease_id uuid,
  add column if not exists lease_until timestamptz,
  add column if not exists delivery_outcome text not null default '';
create index if not exists monitor_push_due on public.hnbgu_notification_outbox(next_attempt_at,created_at) where status='PENDING';

create table if not exists public.monitor_controls (
  singleton boolean primary key default true check(singleton),
  paused boolean not null default false, drafts_paused boolean not null default false
);
insert into public.monitor_controls(singleton) values(true) on conflict do nothing;
create table if not exists public.monitor_control_log (
  id uuid primary key default gen_random_uuid(), actor uuid not null,
  action text not null, target text, created_at timestamptz not null default now()
);
create table if not exists public.monitor_push_receipts (
  digest_key text not null,token_hash text not null,
  accepted_at timestamptz not null default now(),primary key(digest_key,token_hash)
);
create index if not exists monitor_receipt_age on public.monitor_push_receipts(accepted_at);
create table if not exists public.owner_study_drafts (
  id text primary key, source_key text not null, source_hash text not null,
  source_url text not null check(source_url ~ '^https://([a-zA-Z0-9-]+[.])*hnbgu[.]ac[.]in/'),
  subject text not null, audience jsonb not null, topics jsonb not null,
  body text not null default '', provider text not null default '', model text not null default '',
  state text not null default 'PENDING' check(state in ('PENDING','GENERATING','REVIEW','REVIEWED','REJECTED','FAILED')),
  attempts integer not null default 0, next_at timestamptz not null default now(),
  lease_id uuid, lease_until timestamptz, created_at timestamptz not null default now(),
  reviewed_by uuid,reviewed_at timestamptz
);
create index if not exists monitor_draft_due on public.owner_study_drafts(next_at) where state in ('PENDING','GENERATING');
alter table public.monitor_controls enable row level security;
alter table public.monitor_control_log enable row level security;
alter table public.monitor_push_receipts enable row level security;
alter table public.owner_study_drafts enable row level security;
revoke all on public.monitor_controls,public.monitor_control_log,public.monitor_push_receipts,public.owner_study_drafts from public,anon,authenticated,service_role;
grant select,insert on public.monitor_push_receipts,public.owner_study_drafts to service_role;

create or replace function public.monitor_claim_push()
returns jsonb language plpgsql security definer set search_path='' as $$
declare r public.hnbgu_notification_outbox%rowtype;
begin
  if not exists(select 1 from public.monitor_controls where not paused for share) then return null; end if;
  -- Retain receipts for active jobs. Never replay a stale announcement.
  delete from public.monitor_push_receipts t where t.accepted_at<now()-interval '7 days'
    and not exists(select 1 from public.hnbgu_notification_outbox q
      where q.payload->>'dedupe_key'=t.digest_key and q.status='PENDING');
  update public.hnbgu_notification_outbox set status='FAILED',lease_id=null,lease_until=null,
    last_error='Retry window expired'
    where status='PENDING' and (attempts>=10 or created_at < extract(epoch from now()-interval '48 hours')*1000)
      and (lease_until is null or lease_until<=now());
  select * into r from public.hnbgu_notification_outbox
    where status='PENDING' and attempts<10 and next_attempt_at<=now()
      and (lease_until is null or lease_until<=now())
    order by created_at,id limit 1 for update skip locked;
  if not found then return null; end if;
  update public.hnbgu_notification_outbox set lease_id=gen_random_uuid(),
    lease_until=now()+interval '10 minutes', attempts=attempts+1,
    updated_at=(extract(epoch from now())*1000)::bigint
    where id=r.id returning * into r;
  return jsonb_build_object('id',r.id,'payload',r.payload,'lease_id',r.lease_id);
end $$;

create or replace function public.monitor_finish_push(p_id text,p_lease uuid,p_outcome text,p_error text)
returns boolean language plpgsql security definer set search_path='' as $$
begin
  if p_outcome is null or p_outcome not in ('FCM_ACCEPTED','INBOX_ONLY','RETRY') then raise exception 'Invalid outcome'; end if;
  update public.hnbgu_notification_outbox set
    status=case when p_outcome<>'RETRY' then 'SENT' when attempts>=10 then 'FAILED' else 'PENDING' end,
    delivery_outcome=case when p_outcome='RETRY' then '' else p_outcome end,
    last_error=case when p_outcome='RETRY' then left(coalesce(p_error,''),500) else '' end,
    sent_at=case when p_outcome<>'RETRY' then (extract(epoch from now())*1000)::bigint end,
    next_attempt_at=now()+make_interval(secs=>60 * (2 ^ least(attempts,8))::integer),
    lease_id=null,lease_until=null,updated_at=(extract(epoch from now())*1000)::bigint
    where id=p_id and lease_id=p_lease and status='PENDING' and lease_until>now();
  return found;
end $$;

create or replace function public.monitor_claim_study_draft()
returns jsonb language plpgsql security definer set search_path='' as $$
declare r public.owner_study_drafts%rowtype;
begin
  if not exists(select 1 from public.monitor_controls where not drafts_paused for share) then return null; end if;
  update public.owner_study_drafts set state='FAILED',lease_id=null,lease_until=null
    where state='GENERATING' and lease_until<=now() and attempts>=3;
  select * into r from public.owner_study_drafts
    where attempts<3 and next_at<=now() and
      (state='PENDING' or (state='GENERATING' and lease_until<=now()))
    order by (source_key='OWNER_PDF') desc,created_at,id limit 1 for update skip locked;
  if not found then return null; end if;
  update public.owner_study_drafts set state='GENERATING',attempts=attempts+1,
    lease_id=gen_random_uuid(),lease_until=now()+interval '10 minutes'
    where id=r.id returning * into r;
  return to_jsonb(r);
end $$;

create or replace function public.monitor_finish_study_draft(p_id text,p_lease uuid,p_body text,p_provider text,p_model text,p_hash text default '')
returns boolean language plpgsql security definer set search_path='' as $$
begin
  update public.owner_study_drafts set
    state=case when length(btrim(coalesce(p_body,'')))>0 and (source_key<>'OWNER_PDF' or p_hash ~ '^[0-9a-f]{64}$') then 'REVIEW'
      when attempts>=3 then 'FAILED' else 'PENDING' end,
    source_hash=case when source_key='OWNER_PDF' and p_hash ~ '^[0-9a-f]{64}$' then p_hash else source_hash end,
    body=left(coalesce(p_body,''),16000),provider=left(coalesce(p_provider,''),80),
    model=left(coalesce(p_model,''),160),lease_id=null,lease_until=null,
    next_at=now()+make_interval(mins=>30*attempts)
    where id=p_id and lease_id=p_lease and lease_until>now() and state='GENERATING';
  return found;
end $$;

create or replace function public.owner_monitor_delivery_status()
returns jsonb language plpgsql stable security definer set search_path='' as $$
begin
  if not coalesce(public.campusone_is_owner(),false) or not exists (
    select 1 from public.profiles where id=auth.uid() and not is_suspended
  ) then raise exception 'Owner access required' using errcode='42501'; end if;
  return jsonb_build_object(
    'paused',(select paused from public.monitor_controls),
    'drafts_paused',(select drafts_paused from public.monitor_controls),
    'pending',(select count(*) from public.hnbgu_notification_outbox where status='PENDING'),
    'failed',(select count(*) from public.hnbgu_notification_outbox where status='FAILED'),
    'accepted',(select count(*) from public.hnbgu_notification_outbox where delivery_outcome='FCM_ACCEPTED'),
    'inbox_only',(select count(*) from public.hnbgu_notification_outbox where delivery_outcome='INBOX_ONLY'),
    'failures',coalesce((select jsonb_agg(to_jsonb(x)) from
      (select id,attempts,left(payload->>'title',120) as title from public.hnbgu_notification_outbox
        where status='FAILED' and created_at>=extract(epoch from now()-interval '48 hours')*1000
        order by updated_at desc,id limit 20) x),'[]'::jsonb),
    'drafts',coalesce((select jsonb_agg(to_jsonb(x)) from
      (select id,subject,source_url,body,provider,model,state,source_key='OWNER_PDF' as manual,audience->'semesters' as semesters,
         audience->'courseIds' as courses from public.owner_study_drafts
        where state in ('REVIEW','FAILED') order by state desc,created_at,id limit 10) x),'[]'::jsonb),
    'waiting',(select count(*) from public.owner_study_drafts where state in ('PENDING','GENERATING')),
    'history',coalesce((select jsonb_agg(to_jsonb(x)) from
      (select action,created_at from public.monitor_control_log order by created_at desc limit 5) x),'[]'::jsonb));
end $$;

create or replace function public.owner_monitor_delivery_action(p_action text,p_id text default null)
returns boolean language plpgsql security definer set search_path='' as $$
begin
  if not coalesce(public.campusone_is_owner(),false) or not exists (
    select 1 from public.profiles where id=auth.uid() and not is_suspended
  ) then raise exception 'Owner access required' using errcode='42501'; end if;
  if p_action in ('PAUSE','RESUME') then
    update public.monitor_controls set paused=(p_action='PAUSE') where paused<>(p_action='PAUSE');
  elsif p_action in ('STOP_DRAFTS','START_DRAFTS') then
    update public.monitor_controls set drafts_paused=(p_action='STOP_DRAFTS') where drafts_paused<>(p_action='STOP_DRAFTS');
  elsif p_action='RETRY' then
    update public.hnbgu_notification_outbox set status='PENDING',attempts=0,last_error='',
      next_attempt_at=now(),lease_id=null,lease_until=null,delivery_outcome='',
      updated_at=(extract(epoch from now())*1000)::bigint
      where id=p_id and status='FAILED' and created_at>=extract(epoch from now()-interval '48 hours')*1000;
  elsif p_action in ('REVIEWED','REJECTED') then
    update public.owner_study_drafts set state=p_action,reviewed_by=auth.uid(),reviewed_at=now()
      where id=p_id and state='REVIEW';
  elsif p_action='DISMISS_DRAFT' then
    update public.owner_study_drafts set state='REJECTED',reviewed_by=auth.uid(),reviewed_at=now()
      where id=p_id and state='FAILED';
  elsif p_action='RETRY_DRAFT' then
    update public.owner_study_drafts set state='PENDING',attempts=0,next_at=now()
      where id=p_id and state='FAILED';
  else raise exception 'Invalid action'; end if;
  if not found then return false; end if;
  insert into public.monitor_control_log(actor,action,target) values(auth.uid(),p_action,left(p_id,200));
  return true;
end $$;

revoke all on function public.monitor_claim_push(),public.monitor_finish_push(text,uuid,text,text),
  public.monitor_claim_study_draft(),public.monitor_finish_study_draft(text,uuid,text,text,text,text),
  public.owner_monitor_delivery_status(),public.owner_monitor_delivery_action(text,text) from public,anon,authenticated,service_role;
grant execute on function public.monitor_claim_push(),public.monitor_finish_push(text,uuid,text,text),
  public.monitor_claim_study_draft(),public.monitor_finish_study_draft(text,uuid,text,text,text,text) to service_role;
grant execute on function public.owner_monitor_delivery_status(),public.owner_monitor_delivery_action(text,text) to authenticated;
notify pgrst,'reload schema';

-- Accept a topic only for a private review draft. The worker verifies PDF content first.
create or replace function public.owner_request_study_draft(p_url text,p_topic text)
returns boolean language plpgsql security definer set search_path='' as $$
declare
  u text := btrim(coalesce(p_url,''));
  t text := regexp_replace(btrim(coalesce(p_topic,'')),'[[:space:]]+',' ','g');
  k text;
begin
  if not coalesce(public.campusone_is_owner(),false) or not exists (
    select 1 from public.profiles where id=auth.uid() and not is_suspended
  ) then raise exception 'Owner access required' using errcode='42501'; end if;
  if length(u)>1500 or u !~ '^https://(www[.])?hnbgu[.]ac[.]in/sites/default/files/[-a-zA-Z0-9_./%()+,~]+[.][pP][dD][fF]$'
     or u ~* '([.][.]|%2e|%2f|%5c|%00|%25)' or length(t) not between 5 and 160
     or t ~* '(@|https?:|www[.]|[0-9]{7}|[[:cntrl:]])' then
    raise exception 'Provide an official PDF and academic topic' using errcode='22023';
  end if;
  k:='manual_'||md5(u||'|'||lower(t));
  insert into public.owner_study_drafts(id,source_key,source_hash,source_url,subject,audience,topics)
    values(k,'OWNER_PDF','',u,t,'{}',jsonb_build_array(jsonb_build_object('topic',t)))
    on conflict(id) do nothing;
  if not found then return false; end if;
  insert into public.monitor_control_log(actor,action,target) values(auth.uid(),'REQUEST_DRAFT',k);
  return true;
end $$;
revoke all on function public.owner_request_study_draft(text,text) from public,anon,service_role;
grant execute on function public.owner_request_study_draft(text,text) to authenticated;
notify pgrst,'reload schema';
