begin;
insert into auth.users(id,email) values ('a1000000-0000-4000-8000-000000000013','resource-publisher-ci@example.invalid');
insert into public.profiles(id,email,role) values ('a1000000-0000-4000-8000-000000000013','resource-publisher-ci@example.invalid','ADMIN') on conflict(id) do update set role='ADMIN';
set local request.jwt.claim.sub = 'a1000000-0000-4000-8000-000000000013';
insert into public.study_resources(id,section_key,is_flagged,is_hidden) values('resource_vote_fixture','global',false,false);
set local role authenticated;
set local request.jwt.claim.sub = 'a1000000-0000-4000-8000-000000000011';
do $$ begin
  perform public.campusone_vote_resource('resource_vote_fixture');
  if public.campusone_vote_resource('resource_vote_fixture')->>'total' is distinct from '1' then raise exception 'duplicate vote'; end if;
end $$;
set local request.jwt.claim.sub = 'a1000000-0000-4000-8000-000000000012';
do $$ begin
  if exists(select 1 from public.resource_votes where resource_id='resource_vote_fixture') then raise exception 'vote identity leaked'; end if;
  if public.campusone_vote_resource('resource_vote_fixture')->>'total' is distinct from '2' then raise exception 'missing vote'; end if;
end $$;
select true as passed;
rollback;
