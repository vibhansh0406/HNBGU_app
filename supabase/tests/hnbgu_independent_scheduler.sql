begin;
do $$
declare
  t timestamptz := '2026-12-20 10:00:00+00';
begin
  assert not (select enabled from campusone_monitor_private.dispatch_state), 'dispatcher must be disabled';
  assert campusone_monitor_private.dispatch_tick() = 'DISABLED', 'disabled tick must not enqueue';
  assert not has_schema_privilege('authenticated','campusone_monitor_private','USAGE');
  assert not has_schema_privilege('anon','campusone_monitor_private','USAGE');
  assert not has_function_privilege('authenticated','campusone_monitor_private.dispatch_tick()','EXECUTE');
  assert not has_table_privilege('authenticated','net.http_request_queue','SELECT');
  assert not has_table_privilege('anon','net.http_request_queue','SELECT');
  assert (select relrowsecurity from pg_class where oid='campusone_monitor_private.dispatch_state'::regclass);
  assert campusone_monitor_private.dispatch_decision(t,true,'production',null,null,null,null,null,null,null,null)='DUE';
  assert campusone_monitor_private.dispatch_decision(t,true,'production',1,null,null,null,null,null,null,null)='WAITING_HTTP';
  assert campusone_monitor_private.dispatch_decision(t,false,'production',null,null,null,null,null,null,null,null)='DISABLED';
  assert campusone_monitor_private.dispatch_decision(t,true,'production',null,t+interval '5 min',null,null,null,null,null,null)='BACKOFF';
  assert campusone_monitor_private.dispatch_decision(t,true,'production',null,null,null,null,null,t-interval '35 min',t-interval '2 min','RUNNING')='ACTIVE_RUN';
  assert campusone_monitor_private.dispatch_decision(t,true,'production',null,null,null,null,null,t-interval '19 min',t-interval '18 min','SUCCESS')='RECENT_RUN';
  assert campusone_monitor_private.dispatch_decision(t,true,'production',null,null,null,null,null,t-interval '20 min',t-interval '18 min','SUCCESS')='DUE';
  assert campusone_monitor_private.dispatch_decision(t,true,'production',null,null,t-interval '8 min','production',t-interval '7 min',t-interval '30 min',t-interval '29 min','SUCCESS')='WAITING_RUN';
  assert campusone_monitor_private.dispatch_decision(t,true,'production',null,null,t-interval '50 min','production',t-interval '49 min',t-interval '80 min',t-interval '70 min','SUCCESS')='DUE';
  assert campusone_monitor_private.dispatch_decision(t,true,'production',null,null,t-interval '6 min','diagnostic',t-interval '5 min',t-interval '50 min',t-interval '45 min','SUCCESS')='DUE';
  assert campusone_monitor_private.dispatch_decision(t,true,'diagnostic',null,null,null,null,null,t-interval '5 min',t-interval '1 min','RUNNING')='DUE';
  -- No credential is created by migrations. Missing credentials fail closed.
  assert not exists(select 1 from vault.secrets where name='campusone_monitor_actions_dispatch_token');
  update campusone_monitor_private.dispatch_state set enabled=true,mode='diagnostic' where singleton;
  assert campusone_monitor_private.dispatch_tick()='MISSING_CREDENTIAL';
  assert (select pending_request_id is null from campusone_monitor_private.dispatch_state);
end $$;
rollback;
