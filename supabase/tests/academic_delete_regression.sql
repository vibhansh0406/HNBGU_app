begin;
do $test$
declare
  u uuid;
  sid text := 'qa_subject_' || gen_random_uuid()::text;
  tid text := 'qa_slot_' || gen_random_uuid()::text;
  r jsonb;
begin
  select id into u from public.profiles where role='STUDENT' limit 1;
  if u is null then raise exception 'Missing staging student'; end if;
  perform set_config('request.jwt.claim.sub',u::text,true);
  perform set_config('request.jwt.claim.role','service_role',true);
  insert into public.subjects(id,section_key,subject_name,subject_code,is_enrolled) values(sid,'qa_sem1_secA','QA subject',sid,true);
  insert into public.timetable_slots(id,section_key,subject_id,subject_name,subject_code,room_number,day_of_week,start_time,end_time) values(tid,'qa_sem1_secA',sid,'QA subject',sid,'QA',1,'09:00','10:00');
  r:=public.admin_moderate_content('SUBJECT',sid,'DELETE');
  if r->>'ok' is distinct from 'false' then raise exception 'Scheduled subject deletion accepted: %',r; end if;
  perform set_config('request.jwt.claim.role','authenticated',true);
  r:=public.admin_moderate_content('TIMETABLE_SLOT',tid,'DELETE');
  if r->>'ok' is distinct from 'false' then raise exception 'Student deletion accepted: %',r; end if;
  perform set_config('request.jwt.claim.role','service_role',true);
  r:=public.admin_moderate_content('TIMETABLE_SLOT',tid,'DELETE');
  if r->>'ok' is distinct from 'true' or exists(select 1 from public.timetable_slots where id=tid) then raise exception 'Slot removal failed: %',r; end if;
  r:=public.admin_moderate_content('SUBJECT',sid,'DELETE');
  if r->>'ok' is distinct from 'true' or exists(select 1 from public.subjects where id=sid and is_enrolled) then raise exception 'Subject removal failed: %',r; end if;
  if (select count(*) from public.campusone_content_tombstones where target_id in (sid,tid)) <> 2 then raise exception 'Missing tombstones'; end if;
  r:=public.admin_moderate_content('TIMETABLE_SLOT',tid||'_missing','DELETE');
  if r->>'ok' is distinct from 'true' or r->>'server_row_found' is distinct from 'false' or exists(select 1 from public.campusone_content_tombstones where target_id=tid||'_missing') then raise exception 'Local-only cleanup failed: %',r; end if;
end $test$;
rollback;