-- Isolated CI only. All fixture changes are rolled back.
begin;
do $$
begin
  if has_table_privilege('authenticated','public.owner_security_alerts','INSERT')
     or has_table_privilege('authenticated','public.owner_security_alerts','UPDATE')
     or has_table_privilege('authenticated','public.owner_security_push_queue','SELECT')
     or has_function_privilege('authenticated','public.owner_security_claim(integer)','EXECUTE')
     or has_function_privilege('anon','public.owner_security_page(bigint,text)','EXECUTE') then
    raise exception 'Security inbox grants are too broad';
  end if;
end $$;
insert into auth.users(id,email) values ('cf000000-0000-4000-8000-000000009991','security-fixture@example.invalid');
insert into public.profiles(id,full_name,onboarding_completed)
values ('cf000000-0000-4000-8000-000000009991','Security fixture',true)
on conflict(id) do update set onboarding_completed=true;
do $$
begin
  if (select count(*) from public.owner_security_alerts where kind='NEW_USER'
      and target_id='cf000000-0000-4000-8000-000000009991') <> 1 then
    raise exception 'New user alert missing or duplicated';
  end if;
  if not exists(select 1 from public.owner_security_push_queue q join public.owner_security_alerts a
      on a.id=q.alert_id where a.target_id='cf000000-0000-4000-8000-000000009991') then
    raise exception 'Push queue missing';
  end if;
end $$;
set local role authenticated;
select set_config('request.jwt.claim.sub','cf000000-0000-4000-8000-000000009991',true);
select set_config('request.jwt.claims','{"sub":"cf000000-0000-4000-8000-000000009991","role":"authenticated"}',true);
do $$ begin
  begin
    perform public.owner_security_page();
    raise exception 'Non-owner security inbox access';
  exception when insufficient_privilege then null; end;
end $$;
rollback;
