-- Local CI only. No production users or external traffic.
begin;
insert into public.hnbgu_monitor_runs(id,status,started_at,heartbeat_at,notifications_failed)
values ('ba000000-0000-4000-8000-000000000001','PARTIAL',
  (extract(epoch from now())*1000)::bigint,(extract(epoch from now())*1000)::bigint,3);
insert into public.academic_content_review_queue(id, source_document_key, proposed_category, created_at, task_status)
select 'overview-test-'||i, 'overview-source-'||i,'EXAM',1000+i,'UNASSIGNED'
from generate_series(1,501) i;
insert into public.audit_logs(action, created_at)
values ('OVERVIEW_TEST', (extract(epoch from now())*1000)::bigint);

do $$
begin
  if has_function_privilege('anon','public.campusone_owner_overview()','execute')
      or has_function_privilege('service_role','public.campusone_owner_overview()','execute') then
    raise exception 'Unexpected grant';
  end if;
end $$;
set local role authenticated;
select set_config('request.jwt.claim.sub','c1000000-0000-4000-8000-000000000092',true);
select set_config('request.jwt.claims','{"sub":"c1000000-0000-4000-8000-000000000092","role":"authenticated"}',true);
do $$
begin
  begin
    perform public.campusone_owner_overview();
    raise exception 'Non-owner gained access';
  exception when insufficient_privilege then null;
  end;
end $$;
select set_config('request.jwt.claim.sub','b2b52ade-0fcc-4e1d-9c39-ca284789c960',true);
select set_config('request.jwt.claims','{"sub":"b2b52ade-0fcc-4e1d-9c39-ca284789c960","role":"authenticated"}',true);
do $$
declare v jsonb := public.campusone_owner_overview();
begin
  if (v->>'reviews')::int <> 501 or (v->>'unassigned')::int <> 501
     or (v->>'issues')::int <> 1 or (v->>'failures')::int <> 3
     or jsonb_array_length(v->'days') <> 30 or jsonb_array_length(v->'days'->29) <> 6
     or coalesce((v->'days'->29->>5)::int,0) < 1 then
    raise exception 'Incorrect owner totals or daily ordering: %', v;
  end if;
end $$;
rollback;
