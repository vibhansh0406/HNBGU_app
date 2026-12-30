begin isolation level repeatable read;
do $test$
declare
  caller uuid := gen_random_uuid();
  target uuid := gen_random_uuid();
  r jsonb;
begin
  if exists(select from auth.users u where not exists (select from public.profiles p where p.id=u.id))
    then raise exception 'Use isolated staging with a complete directory'; end if;
  insert into auth.users (id,email) values (caller,caller::text||'@example.invalid'),(target,target::text||'@example.invalid');
  perform set_config('request.jwt.claim.sub',caller::text,true);
  perform set_config('request.jwt.claim.role','authenticated',true);
  r := public.admin_delete_user(target);
  if r->>'ok' is distinct from 'false' then raise exception 'Student removal allowed'; end if;
  perform set_config('request.jwt.claim.role','service_role',true);
  r := public.admin_delete_user(target);
  if r->>'ok' is distinct from 'true' or exists(select from public.profiles where id=target)
    then raise exception 'Remove failed %',r; end if;
  r := public.admin_delete_user(caller);
  if r->>'ok' is distinct from 'false' then raise exception 'Self removal allowed'; end if;
  r := public.admin_delete_user(target);
  if r->>'ok' is distinct from 'false' then raise exception 'Reported success twice'; end if;
  r := public.campusone_admin_sync_profiles();
  if r->>'ok' is distinct from 'true' then raise exception 'Repair failed %',r; end if;
  if exists(select from public.profiles where id=target) then raise exception 'Directory refresh recreated removed profile'; end if;
  if not exists(select from auth.users where id=target) then raise exception 'Auth identity lost'; end if;
end $test$;
rollback;
