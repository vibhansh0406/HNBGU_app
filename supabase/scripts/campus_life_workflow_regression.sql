-- Staging-only; requires two synthetic active student profiles. All fixtures rollback.
begin;
set local role authenticated;
select set_config('request.jwt.claim.role','authenticated',true);
select set_config('request.jwt.claim.sub','b2b52ade-0fcc-4e1d-9c39-ca284789c960',true);
do $test$
declare c text:='qa_club_'||txid_current(); e text:='qa_event_'||txid_current(); a uuid; b uuid; j jsonb; future bigint:=(extract(epoch from now()+interval '10 days')*1000)::bigint;
begin
 insert into public.clubs(id,college_id,name,category,is_approved,is_flagged,updated_at) values(c,'hnbgu','QA club','OTHER',true,false,1);
 insert into public.campus_events(id,college_id,club_id,title,venue,event_epoch_millis,is_approved,is_flagged,audience) values(e,'hnbgu',c,'QA event','QA venue',future,true,false,'{"isEntireUniversity":true,"allCampuses":false,"campuses":[],"allCourses":false,"courseIds":[],"allSemesters":false,"semesters":[],"allSections":false,"sections":[]}'::jsonb);
 begin
  insert into public.campus_events(id,college_id,club_id,title,event_epoch_millis) values(e||'_bad','hnbgu','nonexistent_club','QA bad',future);
  raise exception 'orphan insert accepted' using errcode='XX000';
 exception when raise_exception then null; end;
 if (select club_name from public.campus_events where id=e) is distinct from 'QA club' then raise exception 'club name not derived'; end if;
 -- find two existing synthetic student identities without exposing them to client output.
 reset role;
 select p.id into a from public.profiles p where p.role='STUDENT' and p.college_id='hnbgu' and not coalesce(p.is_suspended,false) order by p.id limit 1;
 select p.id into b from public.profiles p where p.role='STUDENT' and p.college_id='hnbgu' and p.id<>a and not coalesce(p.is_suspended,false) order by p.id limit 1;
 if a is null or b is null then raise exception 'Need two test students'; end if;
 set local role authenticated;
 perform set_config('request.jwt.claim.sub',a::text,true);
 j:=public.campusone_set_club_follow(c,true); if j->>'member_count'<>'1' then raise exception 'follow failed %',j; end if;
 j:=public.campusone_set_club_follow(c,true); if j->>'member_count'<>'1' then raise exception 'duplicate follow'; end if;
 j:=public.campusone_set_event_rsvp(e,'GOING'); if j->>'going_count'<>'1' then raise exception 'RSVP failed %',j; end if;
 perform set_config('request.jwt.claim.sub',b::text,true);
 j:=public.campusone_campus_life_feed('hnbgu'); if not exists(select 1 from jsonb_array_elements(j->'events') x where x->>'id'=e and x->>'my_rsvp_status'='NONE') then raise exception 'cross-account RSVP leaked'; end if;
 j:=public.campusone_set_club_follow(c,true); if j->>'member_count'<>'2' then raise exception 'two follows %',j; end if;
 j:=public.campusone_set_event_rsvp(e,'INTERESTED'); if j->>'going_count'<>'1' or j->>'interested_count'<>'1' then raise exception 'two RSVP %',j; end if;
 if (select count(*) from public.campusone_event_rsvps where event_id=e)<>1 then raise exception 'private RSVP rows leaked'; end if;
 begin
 insert into public.clubs(id,college_id,name) values(c||'_denied','hnbgu','unauthorized');
 raise exception 'student insert accepted' using errcode='XX000';
 exception when insufficient_privilege then null; end;
 perform set_config('request.jwt.claim.sub',a::text,true);
 j:=public.campusone_set_event_rsvp(e,'NOT_GOING'); if j->>'going_count'<>'0' or j->>'not_going_count'<>'1' then raise exception 'status transition %',j; end if;
 j:=public.campusone_set_event_rsvp(e,'NONE'); if j->>'not_going_count'<>'0' then raise exception 'RSVP clear %',j; end if;
 j:=public.campusone_set_club_follow(c,false); if j->>'member_count'<>'1' then raise exception 'unfollow %',j; end if;
 perform set_config('request.jwt.claim.sub','b2b52ade-0fcc-4e1d-9c39-ca284789c960',true);
 if public.admin_moderate_content('CLUB',c,'DELETE')->>'ok'<>'false' then raise exception 'linked club deletion accepted'; end if;
 if public.admin_moderate_content('EVENT',e,'DELETE')->>'ok'<>'true' then raise exception 'event deletion failed'; end if;
 if public.admin_moderate_content('CLUB',c,'DELETE')->>'ok'<>'true' then raise exception 'club deletion failed'; end if;
end $test$;
select 'PASS: linked editor contract, orphan rejection, 2 users, idempotency, transitions, private RSVP, student denied and safe deletion' as result;
rollback;
begin;
select set_config('request.jwt.claim.role','service_role',true);
do $test$
declare sid uuid; cid text:='qa_target_'||txid_current(); eid text:='qa_target_event_'||txid_current(); j jsonb; future bigint:=(extract(epoch from now()+interval '3 days')*1000)::bigint;
begin
 select p.id into sid from public.profiles p where p.role='STUDENT' and p.college_id='hnbgu' and not coalesce(p.is_suspended,false) limit 1;
 insert into public.clubs(id,college_id,name,is_approved,is_flagged) values(cid,'hnbgu','QA private',false,false);
 insert into public.campus_events(id,college_id,club_id,title,venue,event_epoch_millis,is_approved,is_flagged,audience)
 values(eid,'hnbgu','','QA targeted','QA',future,true,false,'{"isEntireUniversity":false,"allCampuses":false,"campuses":["wrong campus"],"allCourses":true,"courseIds":[],"allSemesters":true,"semesters":[],"allSections":true,"sections":[]}'::jsonb);
 perform set_config('request.jwt.claim.role','authenticated',true);
 perform set_config('request.jwt.claim.sub',sid::text,true);
 set local role authenticated;
 j:=public.campusone_campus_life_feed('hnbgu');
 if exists(select 1 from jsonb_array_elements(j->'clubs') x where x->>'id'=cid) or exists(select 1 from jsonb_array_elements(j->'events') x where x->>'id'=eid) then raise exception 'Private content visible'; end if;
 if public.campusone_set_event_rsvp(eid,'GOING')->>'ok'<>'false' then raise exception 'Out of scope RSVP allowed'; end if;
 if public.campusone_set_club_follow(cid,true)->>'ok'<>'false' then raise exception 'Unapproved follow allowed'; end if;
end $test$;
select 'PASS: pending club and out-of-audience event hidden and mutations denied' as result;
rollback;