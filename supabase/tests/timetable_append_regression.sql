begin;
do $test$
declare
  u uuid;
  a jsonb := '{"isEntireUniversity":true,"campuses":[],"courseIds":[],"semesters":[],"sections":[]}'::jsonb;
  r jsonb;
  c text := 'qa_append_' || substr(gen_random_uuid()::text,1,8);
begin
  select id into u from public.profiles where role='STUDENT' limit 1;
  if u is null then raise exception 'Run on staging with a synthetic student profile'; end if;
  perform set_config('request.jwt.claim.sub',u::text,true);
  perform set_config('request.jwt.claim.role','service_role',true);
  r := public.campusone_publish_timetable(c,'QA schedule',1,'A','2026-2027','qa.csv','[{"day_of_week":1,"room_number":"A","subject_code":"A","subject_name":"A","start_time":"09:00","end_time":"10:00"}]'::jsonb,a);
  if r->>'ok' is distinct from 'true' then raise exception 'first upload failed: %', r; end if;
  r := public.campusone_publish_timetable(c,'QA schedule',1,'A','2026-27','qa.csv','[{"day":1,"room":"A","subject_code":"B","subject_name":"B","start_time":"10:00","end_time":"11:00"}]'::jsonb,a);
  if r->>'ok' is distinct from 'true' then raise exception 'second upload failed: %', r; end if;
  if (select count(*) from public.timetable_slots where course_code=c) <> 2 then raise exception 'append lost rows'; end if;
  r := public.campusone_publish_timetable(c,'QA schedule',1,'A','2026-27','qa.csv','[{"day":1,"room":"A","subject_code":"B","subject_name":"B","start_time":"10:00","end_time":"11:00"}]'::jsonb,a);
  if r->>'ok' is distinct from 'false' then raise exception 'duplicate accepted: %', r; end if;
  perform set_config('request.jwt.claim.role','authenticated',true);
  r := public.campusone_publish_timetable(c,'QA schedule',1,'A','2026-27','qa.csv','[{"day":2,"room":"A","subject_code":"C","subject_name":"C","start_time":"10:00","end_time":"11:00"}]'::jsonb,a);
  if r->>'ok' is distinct from 'false' then raise exception 'student access accepted: %',r; end if;
end $test$;
rollback;