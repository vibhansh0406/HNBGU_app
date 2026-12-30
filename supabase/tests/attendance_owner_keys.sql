-- Run only on isolated staging after the migration.
begin;
do $$
declare a uuid:=gen_random_uuid(); b uuid:=gen_random_uuid(); s text:='test_'||gen_random_uuid(); d text:=(now() at time zone 'Asia/Kolkata')::date::text; k text:=s||'_'||d||'_t0900';
begin
insert into auth.users(id,email) values (a,a::text||'@example.invalid'),(b,b::text||'@example.invalid');
insert into public.attendance_logs(id,user_id,subject_id,date_iso,status,updated_at) values (k,a::text,s,d,'PRESENT',(extract(epoch from now())*1000)::bigint);
insert into public.attendance_logs(id,user_id,subject_id,date_iso,status,updated_at) values (b::text||':'||k,b::text,s,d,'ABSENT',(extract(epoch from now())*1000)::bigint) on conflict(id) do nothing;
if (select count(*) from public.attendance_logs where subject_id=s)<>2 then raise exception 'same slot collision'; end if;
insert into public.attendance_logs(id,user_id,subject_id,date_iso,status,updated_at) values (a::text||':'||k,a::text,s,d,'ABSENT',(extract(epoch from now())*1000)::bigint) on conflict(id) do update set status=excluded.status;
if (select count(*) from public.attendance_logs where subject_id=s)<>2 or not exists(select from public.attendance_logs where id=k and status='ABSENT') then raise exception 'legacy duplicate'; end if;
if public.campusone_attendance_slot_key(b::text||':'||k,s,d) is distinct from 't0900' then raise exception 'slot mismatch'; end if;
end $$;
rollback;
