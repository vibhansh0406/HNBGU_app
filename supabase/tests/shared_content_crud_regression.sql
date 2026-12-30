begin;
select set_config('request.jwt.claim.role','service_role',true);
do $test$
declare t text; tbl text; col text; id text; result jsonb; n int;
begin
foreach t in array array['ASSIGNMENT','EXAM','SYLLABUS_TOPIC','DIRECTORY_CONTACT','CLUB','EVENT','LOST_FOUND','RESOURCE'] loop
tbl:=case t when 'ASSIGNMENT' then 'assignments' when 'EXAM' then 'exams' when 'SYLLABUS_TOPIC' then 'syllabus_topics' when 'DIRECTORY_CONTACT' then 'directory_contacts' when 'CLUB' then 'clubs' when 'EVENT' then 'campus_events' when 'LOST_FOUND' then 'lost_found_items' when 'RESOURCE' then 'study_resources' end;
col:=case when t in ('CLUB','EVENT','LOST_FOUND','DIRECTORY_CONTACT') then 'college_id' else 'section_key' end;
id:='qa_crud_'||lower(t)||'_'||txid_current();
execute format('insert into public.%I(id,%I) values($1,$2)',tbl,col) using id,case when col='college_id' then 'hnbgu' else 'global' end;
result:=public.admin_moderate_content(t,id,'DELETE');
if result->>'ok' is distinct from 'true' then raise exception 'delete % failed: %',t,result; end if;
execute format('select count(*) from public.%I where id=$1',tbl) into n using id;
if n<>0 or not exists(select 1 from public.campusone_content_tombstones where target_type=t and target_id=id) then raise exception 'missing delete/tombstone %',t; end if;
end loop;
if public.admin_moderate_content('CLUB','qa_missing_club','RESTORE')->>'ok' is distinct from 'false' then raise exception 'false approval'; end if;
perform set_config('request.jwt.claim.role','authenticated',true);
perform set_config('request.jwt.claim.sub',(select p.id::text from public.profiles p where p.role='STUDENT' limit 1),true);
if public.admin_moderate_content('CLUB','qa_missing_club','DELETE')->>'ok' is distinct from 'false' then raise exception 'student allowed'; end if;
end $test$;
select '8 CRUD deletes, tombstones, nonexistent approval and student denial passed' as result;
rollback;