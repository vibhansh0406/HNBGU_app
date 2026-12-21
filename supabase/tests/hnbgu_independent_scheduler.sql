begin;
do $$
declare
  t timestamptz := '2026-12-20 10:00:00+00';
  v_schema text;
  v_ok boolean;
  v_plan text;
begin
  assert not (select enabled from campusone_monitor_private.dispatch_state), 'dispatcher must be disabled';
  assert campusone_monitor_private.dispatch_tick() = 'DISABLED', 'disabled tick must not dispatch';
  assert not has_schema_privilege('authenticated','campusone_monitor_private','USAGE'), 'authenticated schema access';
  assert not has_schema_privilege('anon','campusone_monitor_private','USAGE'), 'anonymous schema access';
  assert not has_function_privilege('authenticated','campusone_monitor_private.dispatch_tick()','EXECUTE'), 'authenticated dispatch access';
  assert not has_function_privilege('anon','campusone_monitor_private.dispatch_tick()','EXECUTE'), 'anonymous dispatch access';
  assert (select relrowsecurity from pg_class where oid='campusone_monitor_private.dispatch_state'::regclass), 'RLS missing';
  assert campusone_monitor_private.dispatch_decision(t,true,'production',null,null,null,null,null,null,null)='DUE';
  assert campusone_monitor_private.dispatch_decision(t,false,'production',null,null,null,null,null,null,null)='DISABLED';
  assert campusone_monitor_private.dispatch_decision(t,true,'production',t+interval '5 min',null,null,null,null,null,null)='BACKOFF';
  assert campusone_monitor_private.dispatch_decision(t,true,'production',null,null,null,null,t-interval '35 min',t-interval '2 min','RUNNING')='ACTIVE_RUN';
  assert campusone_monitor_private.dispatch_decision(t,true,'production',null,null,null,null,t-interval '19 min',t-interval '18 min','SUCCESS')='RECENT_RUN';
  assert campusone_monitor_private.dispatch_decision(t,true,'production',null,null,null,null,t-interval '20 min',t-interval '18 min','SUCCESS')='DUE';
  assert campusone_monitor_private.dispatch_decision(t,true,'production',null,t-interval '8 min','production',t-interval '7 min',t-interval '30 min',t-interval '29 min','SUCCESS')='WAITING_RUN';
  assert campusone_monitor_private.dispatch_decision(t,true,'production',null,t-interval '50 min','production',t-interval '49 min',t-interval '80 min',t-interval '70 min','SUCCESS')='DUE';
  assert campusone_monitor_private.dispatch_decision(t,true,'production',null,t-interval '6 min','diagnostic',t-interval '5 min',t-interval '50 min',t-interval '45 min','SUCCESS')='DUE';
  assert campusone_monitor_private.dispatch_decision(t,true,'diagnostic',null,null,null,null,t-interval '5 min',t-interval '1 min','RUNNING')='DUE';
  -- Plan the actual composite HTTP request without executing it; verify
  -- options in this extension version. All test values are synthetic.
  select n.nspname into strict v_schema from pg_extension e
    join pg_namespace n on n.oid=e.extnamespace where e.extname='http';
  execute 'EXPLAIN (COSTS OFF) '||campusone_monitor_private.dispatch_http_sql(v_schema)
    into v_plan using 'synthetic-test-only','{}';
  assert v_plan is not null;
  execute format('select %I.http_set_curlopt($1,$2)',v_schema)
    into v_ok using 'CURLOPT_TIMEOUT_MS','10000'; assert v_ok;
  execute format('select %I.http_set_curlopt($1,$2)',v_schema)
    into v_ok using 'CURLOPT_CONNECTTIMEOUT_MS','5000'; assert v_ok;
  execute format('select %I.http_set_curlopt($1,$2)',v_schema)
    into v_ok using 'CURLOPT_SSL_VERIFYPEER','1'; assert v_ok;
  execute format('select %I.http_set_curlopt($1,$2)',v_schema)
    into v_ok using 'CURLOPT_SSL_VERIFYHOST','2'; assert v_ok;
  execute format('select %I.http_reset_curlopt()',v_schema);
  assert not exists(select 1 from vault.secrets where name='campusone_monitor_actions_dispatch_token');
  update campusone_monitor_private.dispatch_state set enabled=true,mode='diagnostic' where singleton;
  assert campusone_monitor_private.dispatch_tick()='MISSING_CREDENTIAL';
  assert (select last_attempt_at is null from campusone_monitor_private.dispatch_state);
end $$;
rollback;
