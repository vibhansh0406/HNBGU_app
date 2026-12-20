-- Independent dispatcher; deployed disabled. No credential or data publication
-- is performed by this migration. Existing GitHub cron remains the fallback.
create extension if not exists pg_cron;
create extension if not exists pg_net;

-- pg_net's extension-owned queue contains outgoing authorization headers.
-- HNBGU did not previously use this extension: keep its internals server-only.
revoke all on table net.http_request_queue, net._http_response
  from public, anon, authenticated, service_role;
revoke usage on schema net from public, anon, authenticated, service_role;

create schema if not exists campusone_monitor_private;
revoke all on schema campusone_monitor_private from public, anon, authenticated, service_role;

create table if not exists campusone_monitor_private.dispatch_state (
  singleton boolean primary key default true check (singleton),
  enabled boolean not null default false,
  mode text not null default 'diagnostic' check (mode in ('diagnostic', 'production')),
  pending_request_id bigint,
  last_attempt_at timestamptz,
  last_attempt_mode text check (last_attempt_mode in ('diagnostic', 'production')),
  accepted_at timestamptz,
  last_http_status integer,
  consecutive_failures integer not null default 0 check (consecutive_failures between 0 and 12),
  next_attempt_at timestamptz,
  last_tick_at timestamptz,
  last_outcome text not null default 'DISABLED'
);
alter table campusone_monitor_private.dispatch_state enable row level security;
revoke all on campusone_monitor_private.dispatch_state from public, anon, authenticated, service_role;
insert into campusone_monitor_private.dispatch_state(singleton) values (true)
on conflict (singleton) do nothing;

-- Pure decision function, tested without network or production credentials.
create or replace function campusone_monitor_private.dispatch_decision(
  p_now timestamptz, p_enabled boolean, p_mode text, p_pending bigint,
  p_next_attempt timestamptz, p_last_attempt timestamptz,
  p_last_mode text, p_accepted timestamptz,
  p_started timestamptz, p_heartbeat timestamptz, p_run_status text
) returns text
language sql immutable security invoker set search_path = ''
as $$
  select case
    when p_pending is not null then 'WAITING_HTTP'
    when not p_enabled then 'DISABLED'
    when p_next_attempt > p_now then 'BACKOFF'
    when p_mode = 'diagnostic' then 'DUE'
    when p_run_status = 'RUNNING' and p_heartbeat > p_now - interval '90 minutes' then 'ACTIVE_RUN'
    when p_started > p_now - interval '20 minutes' then 'RECENT_RUN'
    when p_last_mode = 'production' and p_accepted is not null
      and (p_started is null or p_started < p_last_attempt)
      and p_accepted > p_now - interval '45 minutes' then 'WAITING_RUN'
    else 'DUE'
  end
$$;
revoke all on function campusone_monitor_private.dispatch_decision(
  timestamptz,boolean,text,bigint,timestamptz,timestamptz,text,timestamptz,timestamptz,timestamptz,text
) from public, anon, authenticated, service_role;

create or replace function campusone_monitor_private.dispatch_tick()
returns text language plpgsql security invoker set search_path = ''
as $$
declare
  s campusone_monitor_private.dispatch_state%rowtype;
  v_now timestamptz := clock_timestamp();
  v_status integer;
  v_timed_out boolean;
  v_found boolean;
  v_started timestamptz;
  v_heartbeat timestamptz;
  v_run_status text;
  v_decision text;
  v_token text;
  v_request bigint;
  v_failures integer;
begin
  -- Cron and any owner diagnostic invocation share this transactional lock.
  select * into strict s from campusone_monitor_private.dispatch_state
    where singleton for update;
  if not s.enabled and s.pending_request_id is null then
    return 'DISABLED';
  end if;
  update campusone_monitor_private.dispatch_state set last_tick_at=v_now
    where singleton;

  -- Reconcile HTTP asynchronously, without reading or storing response bodies.
  if s.pending_request_id is not null then
    select status_code, timed_out into v_status, v_timed_out
      from net._http_response where id=s.pending_request_id
      order by created desc limit 1;
    v_found := found;
    if not v_found and s.last_attempt_at > v_now - interval '10 minutes' then
      return 'WAITING_HTTP';
    end if;
    if v_found and not coalesce(v_timed_out,false) and v_status in (200,201,202,204) then
      update campusone_monitor_private.dispatch_state set
        pending_request_id=null, accepted_at=v_now, last_http_status=v_status,
        consecutive_failures=0, next_attempt_at=null, last_outcome='ACCEPTED'
        where singleton;
    else
      v_failures := least(s.consecutive_failures+1,12);
      update campusone_monitor_private.dispatch_state set
        pending_request_id=null, accepted_at=null, last_http_status=v_status,
        consecutive_failures=v_failures,
        next_attempt_at=v_now + case when v_status in (401,403,404,422,429)
          then interval '1 hour'
          else make_interval(mins => least(60, 5 * (2 ^ least(v_failures-1,4))::integer)) end,
        last_outcome=case when not v_found then 'RESPONSE_TIMEOUT'
          when v_status in (401,403,404,422) then 'CONFIG_ERROR'
          else 'HTTP_RETRY' end
        where singleton;
    end if;
    select * into strict s from campusone_monitor_private.dispatch_state where singleton;
  end if;

  -- A diagnostic is explicitly requested once; it never publishes content.
  -- It disables itself after enqueue, but future ticks still reconcile HTTP.
  if not s.enabled then return s.last_outcome; end if;

  select to_timestamp(started_at/1000.0), to_timestamp(heartbeat_at/1000.0), status
    into v_started,v_heartbeat,v_run_status
    from public.hnbgu_monitor_runs
    where trigger_type in ('schedule','workflow_dispatch')
    order by started_at desc limit 1;

  v_decision := campusone_monitor_private.dispatch_decision(
    v_now,s.enabled,s.mode,s.pending_request_id,s.next_attempt_at,
    s.last_attempt_at,s.last_attempt_mode,s.accepted_at,
    v_started,v_heartbeat,v_run_status);
  if v_decision <> 'DUE' then return v_decision; end if;

  select decrypted_secret into v_token from vault.decrypted_secrets
    where name='campusone_monitor_actions_dispatch_token' limit 1;
  if v_token is null or length(trim(v_token))=0 then
    update campusone_monitor_private.dispatch_state set
      last_outcome='MISSING_CREDENTIAL', next_attempt_at=v_now+interval '1 hour'
      where singleton;
    return 'MISSING_CREDENTIAL';
  end if;

  -- Fixed repo/workflow/branch; only the private owner cron can send requests.
  -- No custom URL, shell, client-controlled input or plaintext token in state.
  begin
    select net.http_post(
      url := 'https://api.github.com/repos/vibhansh0406/HNBGU_app/actions/workflows/hnbgu-monitor.yml/dispatches',
      headers := jsonb_build_object('Authorization','Bearer '||v_token,
                                    'Accept','application/vnd.github+json',
                                    'Content-Type','application/json'),
      body := jsonb_build_object('ref','main','inputs',jsonb_build_object(
        'mode',s.mode,'origin','supabase-cron')),
      timeout_milliseconds := 15000
    ) into v_request;
  exception when others then
    -- Do not persist SQLERRM or outward headers: either could reveal credentials.
    update campusone_monitor_private.dispatch_state set
      last_outcome='ENQUEUE_ERROR', next_attempt_at=v_now+interval '15 minutes',
      consecutive_failures=least(s.consecutive_failures+1,12)
      where singleton;
    return 'ENQUEUE_ERROR';
  end;
  update campusone_monitor_private.dispatch_state set
    pending_request_id=v_request, last_attempt_at=v_now, last_attempt_mode=s.mode,
    accepted_at=null, last_outcome='QUEUED', last_http_status=null,
    enabled=case when s.mode='diagnostic' then false else s.enabled end
    where singleton;
  return 'QUEUED';
end
$$;
revoke all on function campusone_monitor_private.dispatch_tick()
  from public, anon, authenticated, service_role;

-- A disabled migration can be replayed in CI without any external dispatch.
select cron.schedule('campusone-hnbgu-dispatch', '*/5 * * * *',
  'select campusone_monitor_private.dispatch_tick()');
