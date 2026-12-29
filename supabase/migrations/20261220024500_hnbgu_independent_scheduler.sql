-- SUPERSEDED 29 Dec 2026 — DO NOT APPLY to production.
-- ADR-20261229-monitor-worker-sentinel replaced this Supabase pg_cron/http/Vault
-- dispatcher with the Cloudflare Worker `campusone-hnbgu-sentinel` and a GitHub
-- App installation token. Retained only because verify-migrations replays it locally.
--
-- Independent dispatcher; deployed disabled. No credentials/publication are
-- performed by this migration. GitHub's original schedule remains a fallback.
create extension if not exists pg_cron;
create schema if not exists campusone_monitor_private;
revoke all on schema campusone_monitor_private from public, anon, authenticated, service_role;

-- A single short synchronous dispatch avoids storing a Vault authorization
-- header in pg_net's extension-owned HTTP queue (whose grants are platform-owned).
-- In a fresh project install HTTP into our unexposed schema.
create extension if not exists http with schema campusone_monitor_private;

create table if not exists campusone_monitor_private.dispatch_state (
  singleton boolean primary key default true check (singleton),
  enabled boolean not null default false,
  mode text not null default 'diagnostic' check (mode in ('diagnostic', 'production')),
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

-- Pure decision function; exercised without network/production credentials.
create or replace function campusone_monitor_private.dispatch_decision(
  p_now timestamptz, p_enabled boolean, p_mode text,
  p_next_attempt timestamptz, p_last_attempt timestamptz,
  p_last_mode text, p_accepted timestamptz,
  p_started timestamptz, p_heartbeat timestamptz, p_run_status text
) returns text
language sql immutable security invoker set search_path = ''
as $$
  select case
    when not p_enabled then 'DISABLED'
    when p_next_attempt > p_now then 'BACKOFF'
    when p_mode = 'diagnostic' then 'DUE'
    when p_run_status = 'RUNNING' and p_heartbeat > p_now - interval '90 minutes' then 'ACTIVE_RUN'
    when p_started > p_now - interval '20 minutes' then 'RECENT_RUN'
    when p_last_mode = 'production' and p_accepted is not null
      and (p_started is null or p_started < p_last_attempt - interval '2 minutes')
      and p_accepted > p_now - interval '45 minutes' then 'WAITING_RUN'
    else 'DUE'
  end
$$;
revoke all on function campusone_monitor_private.dispatch_decision(
  timestamptz,boolean,text,timestamptz,timestamptz,text,timestamptz,timestamptz,timestamptz,text
) from public, anon, authenticated, service_role;

-- Exact, fixed request statement can be planned in CI without executing HTTP.
create or replace function campusone_monitor_private.dispatch_http_sql(p_schema text)
returns text language sql immutable security invoker set search_path = ''
as $fn$
  select format(
    'select status from %1$I.http(row(''POST'',
      ''https://api.github.com/repos/vibhansh0406/HNBGU_app/actions/workflows/hnbgu-monitor.yml/dispatches'',
      array[row(''Authorization'',''Bearer ''||$1)::%1$I.http_header,
            row(''Accept'',''application/vnd.github+json'')::%1$I.http_header,
            row(''User-Agent'',''CampusOneMonitorDispatcher'')::%1$I.http_header],
      ''application/json'',$2)::%1$I.http_request)', p_schema)
$fn$;
revoke all on function campusone_monitor_private.dispatch_http_sql(text)
  from public, anon, authenticated, service_role;

create or replace function campusone_monitor_private.dispatch_tick()
returns text language plpgsql security invoker set search_path = ''
as $$
declare
  s campusone_monitor_private.dispatch_state%rowtype;
  v_now timestamptz := clock_timestamp();
  v_status integer;
  v_started timestamptz;
  v_heartbeat timestamptz;
  v_run_status text;
  v_decision text;
  v_token text;
  v_http_schema text;
  v_body text;
  v_failures integer;
  v_configured boolean;
begin
  -- Cron and any owner diagnostic invocation share this transactional lock.
  select * into strict s from campusone_monitor_private.dispatch_state
    where singleton for update;
  if not s.enabled then return 'DISABLED'; end if;

  update campusone_monitor_private.dispatch_state set last_tick_at=v_now
    where singleton;
  select to_timestamp(started_at/1000.0),to_timestamp(heartbeat_at/1000.0),status
    into v_started,v_heartbeat,v_run_status
    from public.hnbgu_monitor_runs
    where trigger_type in ('schedule','workflow_dispatch')
    order by started_at desc limit 1;

  v_decision := campusone_monitor_private.dispatch_decision(
    v_now,s.enabled,s.mode,s.next_attempt_at,s.last_attempt_at,s.last_attempt_mode,
    s.accepted_at,v_started,v_heartbeat,v_run_status);
  if v_decision <> 'DUE' then return v_decision; end if;

  select decrypted_secret into v_token from vault.decrypted_secrets
    where name='campusone_monitor_actions_dispatch_token' limit 1;
  if v_token is null or length(trim(v_token))=0 then
    update campusone_monitor_private.dispatch_state set
      last_outcome='MISSING_CREDENTIAL',next_attempt_at=v_now+interval '1 hour'
      where singleton;
    return 'MISSING_CREDENTIAL';
  end if;

  -- Discover the extension schema, including a preinstalled extension in a
  -- disposable CI instance. Identifiers are quoted; the secret is a parameter.
  select n.nspname into strict v_http_schema from pg_extension e
    join pg_namespace n on n.oid=e.extnamespace where e.extname='http';
  v_body := jsonb_build_object('ref','main','inputs',jsonb_build_object(
      'mode',s.mode,'origin','supabase-cron'))::text;
  begin
    execute format('select %I.http_reset_curlopt()',v_http_schema);
    execute format('select %I.http_set_curlopt($1,$2)',v_http_schema)
       into v_configured using 'CURLOPT_TIMEOUT_MS','10000';
    if v_configured is distinct from true then raise exception 'HTTP timeout setup failed'; end if;
    execute format('select %I.http_set_curlopt($1,$2)',v_http_schema)
       into v_configured using 'CURLOPT_CONNECTTIMEOUT_MS','5000';
    if v_configured is distinct from true then raise exception 'HTTP connection timeout setup failed'; end if;
    execute format('select %I.http_set_curlopt($1,$2)',v_http_schema)
       into v_configured using 'CURLOPT_SSL_VERIFYPEER','1';
    if v_configured is distinct from true then raise exception 'TLS verification setup failed'; end if;
    execute format('select %I.http_set_curlopt($1,$2)',v_http_schema)
       into v_configured using 'CURLOPT_SSL_VERIFYHOST','2';
    if v_configured is distinct from true then raise exception 'TLS host verification setup failed'; end if;
    execute campusone_monitor_private.dispatch_http_sql(v_http_schema)
      into v_status using v_token,v_body;
    execute format('select %I.http_reset_curlopt()',v_http_schema);
  exception when others then
    -- A timed out request could have reached GitHub. Retry with backoff;
    -- the runner's independent freshness check prevents duplicate ingestion.
    begin
      execute format('select %I.http_reset_curlopt()',v_http_schema);
    exception when others then null;
    end;
    v_status := null;
  end;
  v_token := null;
  v_now := clock_timestamp();

  if v_status in (200,201,202,204) then
    update campusone_monitor_private.dispatch_state set
      enabled=case when s.mode='diagnostic' then false else s.enabled end,
      last_attempt_at=v_now,last_attempt_mode=s.mode,accepted_at=v_now,
      last_http_status=v_status,consecutive_failures=0,next_attempt_at=null,
      last_outcome='ACCEPTED' where singleton;
    return 'ACCEPTED';
  end if;

  v_failures := least(s.consecutive_failures+1,12);
  v_decision := case
    when v_status is null then 'HTTP_INDETERMINATE'
    when v_status in (401,403,404,422) then 'CONFIG_ERROR'
    else 'HTTP_RETRY' end;
  update campusone_monitor_private.dispatch_state set
    enabled=case when s.mode='diagnostic' then false else s.enabled end,
    last_attempt_at=v_now,last_attempt_mode=s.mode,accepted_at=null,
    last_http_status=v_status,consecutive_failures=v_failures,
    next_attempt_at=v_now+case when v_status in (401,403,404,422,429)
      then interval '1 hour'
      else make_interval(mins=>least(60,5*(2^least(v_failures-1,4))::integer)) end,
    last_outcome=v_decision where singleton;
  return v_decision;
end
$$;
revoke all on function campusone_monitor_private.dispatch_tick()
  from public, anon, authenticated, service_role;

-- New job is inert until the private state is explicitly enabled.
select cron.schedule('campusone-hnbgu-dispatch','*/5 * * * *',
  'select campusone_monitor_private.dispatch_tick()');
