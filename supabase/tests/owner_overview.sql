-- Local CI only. No production users or external traffic.
begin;
-- More than one legacy Android directory page. Only synthetic, transaction-local records.
insert into auth.users(id,email)
select ('cf000000-0000-4000-8000-'||lpad(i::text,12,'0'))::uuid, 'directory-'||i||'@example.invalid'
  from generate_series(1,501) i;
insert into public.profiles(id,full_name,email,course_name)
select id, 'Directory fixture', email, 'Fixture course' from auth.users where email like 'directory-%@example.invalid'
on conflict(id) do update set full_name=excluded.full_name,email=excluded.email,course_name=excluded.course_name;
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
  if has_function_privilege('anon','public.campusone_owner_profiles(text,text,text,text)','execute')
      or has_function_privilege('anon','public.campusone_owner_overview()','execute')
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
    perform public.campusone_owner_profiles();
    raise exception 'Non-owner gained directory access';
  exception when insufficient_privilege then null;
  end;
  begin
    perform public.campusone_owner_overview();
    raise exception 'Non-owner gained access';
  exception when insufficient_privilege then null;
  end;
end $$;
select set_config('request.jwt.claim.sub','b2b52ade-0fcc-4e1d-9c39-ca284789c960',true);
select set_config('request.jwt.claims','{"sub":"b2b52ade-0fcc-4e1d-9c39-ca284789c960","role":"authenticated"}',true);
do $$
declare
  v jsonb := public.campusone_owner_overview();
  page jsonb;
  cursor_id text := '';
  found_count int := 0;
begin
  for i in 1..11 loop
    page := public.campusone_owner_profiles('FIXTURE COURSE','STUDENT','ACTIVE',cursor_id);
    if jsonb_array_length(page->'rows')>50 or (page->'rows'->0->>'id') <= cursor_id then
      raise exception 'Invalid directory page';
    end if;
    found_count := found_count + jsonb_array_length(page->'rows');
    cursor_id := page->'rows'->-1->>'id';
    exit when not (page->>'more')::boolean;
  end loop;
  if found_count <> 501 or (page->>'more')::boolean
      or jsonb_array_length(public.campusone_owner_profiles('directory-501@EXAMPLE.invalid')->'rows') <> 1
      or jsonb_array_length(public.campusone_owner_profiles('Fixture course','', 'SUSPENDED')->'rows') <> 0
      or jsonb_array_length(public.campusone_owner_profiles('directory-%@example.invalid')->'rows') <> 0 then
    raise exception 'Directory lookup or pagination failed: % rows', found_count;
  end if;
  if (v->>'reviews')::int <> 501 or (v->>'unassigned')::int <> 501
     or (v->>'issues')::int <> 1 or (v->>'failures')::int <> 3
     or jsonb_array_length(v->'days') <> 30 or jsonb_array_length(v->'days'->29) <> 6
     or coalesce((v->'days'->29->>5)::int,0) < 1 then
    raise exception 'Incorrect owner totals or daily ordering: %', v;
  end if;
end $$;
rollback;

-- Include the owner security inbox regression in the isolated migration bootstrap job.
\ir ../migrations/20261221000200_owner_security_alerts.sql
\ir owner_security_alerts.sql

\ir ../migrations/20261221000300_monitor_delivery_and_study_drafts.sql
\ir monitor_delivery.sql
