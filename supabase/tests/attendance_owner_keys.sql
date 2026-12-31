-- Run only on isolated staging after the migration.
begin;
do $$
declare a uuid:=gen_random_uuid(); b uuid:=gen_random_uuid(); s text:='test_'||gen_random_uuid(); d text:=(now() at time zone 'Asia/Kolkata')::date::text; k text:=s||'_'||d||'_t0900';
begin
insert into auth.users(id,email) values (a,a::text||'@example.invalid'),(b,b::text||'@example.invalid');
perform set_config('request.jwt.claim.sub',a::text,true);
perform set_config('request.jwt.claim.role','authenticated',true);
set local role authenticated;
insert into public.attendance_logs(id,user_id,subject_id,date_iso,status,updated_at) values (k,a::text,s,d,'PRESENT',(extract(epoch from now())*1000)::bigint);
perform set_config('request.jwt.claim.sub',b::text,true);
if exists(select from public.attendance_logs where id=k) then raise exception 'cross-account read'; end if;
insert into public.attendance_logs(id,user_id,subject_id,date_iso,status,updated_at) values (b::text||':'||k,b::text,s,d,'ABSENT',(extract(epoch from now())*1000)::bigint) on conflict(id) do nothing;
if (select count(*) from public.attendance_logs where subject_id=s)<>1 then raise exception 'same slot collision'; end if;
perform set_config('request.jwt.claim.sub',a::text,true);
insert into public.attendance_logs(id,user_id,subject_id,date_iso,status,updated_at) values (a::text||':'||k,a::text,s,d,'ABSENT',(extract(epoch from now())*1000)::bigint) on conflict(id) do update set status=excluded.status;
reset role;
if (select count(*) from public.attendance_logs where subject_id=s)<>2 or not exists(select from public.attendance_logs where id=k and status='ABSENT') then raise exception 'legacy duplicate'; end if;
if to_regprocedure('public.campusone_attendance_slot_key(text,text,text)') is not null then
  if public.campusone_attendance_slot_key(b::text||':'||k,s,d) is distinct from 't0900' then raise exception 'slot mismatch'; end if;
end if;
end $$;
rollback;
