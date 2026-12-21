-- Isolated bootstrap fixtures only.
begin;
do $$ begin
  if has_function_privilege('authenticated','public.monitor_claim_push()','EXECUTE')
    or has_function_privilege('authenticated','public.monitor_claim_study_draft()','EXECUTE')
    or has_table_privilege('authenticated','public.owner_study_drafts','SELECT')
    or has_table_privilege('authenticated','public.monitor_push_receipts','SELECT')
    or has_function_privilege('anon','public.owner_monitor_delivery_status()','EXECUTE') then
    raise exception 'Unexpected monitor privileges';
  end if;
end $$;
insert into auth.users(id,email) values ('b2b52ade-0fcc-4e1d-9c39-ca284789c960','delivery-owner@example.invalid')
 on conflict(id) do nothing;
insert into public.profiles(id,full_name,is_suspended) values
 ('b2b52ade-0fcc-4e1d-9c39-ca284789c960','Owner fixture',false)
 on conflict(id) do update set is_suspended=false;
set local role authenticated;
select set_config('request.jwt.claim.sub','cf000000-0000-4000-8000-000000009992',true);
select set_config('request.jwt.claims','{"sub":"cf000000-0000-4000-8000-000000009992","role":"authenticated"}',true);
do $$ begin
  begin
    perform public.owner_monitor_delivery_action('PAUSE');
    raise exception 'Non-owner changed delivery';
  exception when insufficient_privilege then null; end;
  begin
    perform public.owner_monitor_delivery_status();
    raise exception 'Non-owner read drafts';
  exception when insufficient_privilege then null; end;
end $$;
select set_config('request.jwt.claim.sub','b2b52ade-0fcc-4e1d-9c39-ca284789c960',true);
select set_config('request.jwt.claims','{"sub":"b2b52ade-0fcc-4e1d-9c39-ca284789c960","role":"authenticated"}',true);
select public.owner_monitor_delivery_action('PAUSE');
reset role;
insert into public.hnbgu_notification_outbox(id,payload) values ('delivery-test','{"persist_inbox":true}');
do $$ begin
  if public.monitor_claim_push() is not null then raise exception 'Paused queue was claimed'; end if;
end $$;
set local role authenticated;
select public.owner_monitor_delivery_action('RESUME');
reset role;
insert into public.owner_study_drafts(id,source_key,source_hash,source_url,subject,audience,topics)
values('draft-test','doc','v1','https://hnbgu.ac.in/course.pdf','Geology','{}','[]');
do $$ declare r jsonb; begin
  r:=public.monitor_claim_push();
  if r->>'id' is distinct from 'delivery-test' then raise exception 'Wrong claim'; end if;
  if public.monitor_claim_push() is not null then raise exception 'Duplicate claim'; end if;
  if public.monitor_finish_push('delivery-test',gen_random_uuid(),'FCM_ACCEPTED','') then
    raise exception 'Invalid lease accepted'; end if;
  if not public.monitor_finish_push('delivery-test',(r->>'lease_id')::uuid,'INBOX_ONLY','') then
    raise exception 'Valid lease rejected'; end if;
  r:=public.monitor_claim_study_draft();
  if not public.monitor_finish_study_draft('draft-test',(r->>'lease_id')::uuid,'Example','fixture','fixture') then
    raise exception 'Draft finish failed'; end if;
end $$;
set local role authenticated;
do $$ begin
  if (public.owner_monitor_delivery_status()->>'inbox_only')::int<>1 then raise exception 'Inbox reporting'; end if;
  if not public.owner_monitor_delivery_action('REVIEWED','draft-test') or
      public.owner_monitor_delivery_action('REJECTED','draft-test') then raise exception 'Invalid review transition'; end if;
end $$;
do $$ begin
  begin
    perform public.owner_request_study_draft('https://example.invalid/sites/default/files/test.pdf','Igneous rocks');
    raise exception 'External source accepted';
  exception when invalid_parameter_value then null; end;
  if not public.owner_request_study_draft('https://www.hnbgu.ac.in/sites/default/files/test%20course.pdf','Igneous rocks') then
    raise exception 'Official request failed'; end if;
  if public.owner_request_study_draft('https://www.hnbgu.ac.in/sites/default/files/test%20course.pdf','IGNEOUS   rocks') then
    raise exception 'Duplicate request'; end if;
end $$;
reset role;
do $$ begin
  if (select count(*) from public.monitor_control_log)<>4 then raise exception 'Missing audit'; end if;
end $$;
rollback;
