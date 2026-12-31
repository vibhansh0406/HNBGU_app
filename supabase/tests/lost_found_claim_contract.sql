begin;
set local request.jwt.claim.sub = 'a1000000-0000-4000-8000-000000000011';
insert into public.lost_found_items(id,poster_uid,poster_phone,is_hidden,is_resolved)
values('lf_contract_fixture',auth.uid()::text,'synthetic-contact',false,false);
set local role authenticated;
set local request.jwt.claim.sub = 'a1000000-0000-4000-8000-000000000012';
do $$ begin
 if not exists(select 1 from public.lost_found_items where id='lf_contract_fixture' and poster_phone='' and poster_email='') or
 has_table_privilege('authenticated','public.lost_found_private_contacts','select') then raise exception 'contact isolation failed'; end if;
end $$;
insert into public.content_reports(target_type,target_id,reporter_id) values('LOST_FOUND','lf_contract_fixture',auth.uid());
insert into public.lost_found_contact_requests(id,item_id,poster_uid,requester_uid,status)
values('lf_contract_request','lf_contract_fixture','a1000000-0000-4000-8000-000000000011',auth.uid()::text,'PENDING');
do $$ begin
 begin
  update public.lost_found_contact_requests set status='ACCEPTED' where id='lf_contract_request';
 exception when raise_exception then
  if sqlerrm <> 'Only the poster may decide a pending claim' then raise; end if;
 end;
 if exists(select 1 from public.lost_found_contact_requests where id='lf_contract_request' and status <> 'PENDING') then raise exception 'requester changed status'; end if;
end $$;
set local request.jwt.claim.sub = 'a1000000-0000-4000-8000-000000000011';
update public.lost_found_contact_requests set status='ACCEPTED',revealed_contact_info='ignored' where id='lf_contract_request';
set local request.jwt.claim.sub = 'a1000000-0000-4000-8000-000000000012';
do $$ begin
 if not exists(select 1 from public.lost_found_contact_requests where id='lf_contract_request' and status='ACCEPTED' and revealed_contact_info='synthetic-contact') then raise exception 'missing contact'; end if;
end $$;
set local request.jwt.claim.sub = 'a1000000-0000-4000-8000-000000000013';
do $$ begin
 if exists(select 1 from public.lost_found_contact_requests where id='lf_contract_request') then raise exception 'unrelated reader'; end if;
end $$;
select true as passed;
rollback;
