-- Evaluate the request identity once per statement. Preserve each policy's
-- command, role list, row predicates and implicit WITH CHECK behavior.
do $policy$
declare
  p record;
  ddl text;
begin
  perform set_config('lock_timeout','3s',true);
  for p in
    select * from pg_catalog.pg_policies
    where schemaname = 'public'
      and concat(qual,with_check) like '%auth.uid()%'
      and concat(qual,with_check) not like '%SELECT auth.uid()%'
    order by tablename, policyname
  loop
    ddl := format('alter policy %I on public.%I',p.policyname,p.tablename);
    if p.qual like '%auth.uid()%' then
      ddl := ddl || format(' using (%s)', replace(p.qual,'auth.uid()','(select auth.uid())'));
    end if;
    if p.with_check like '%auth.uid()%' then
      ddl := ddl || format(' with check (%s)', replace(p.with_check,'auth.uid()','(select auth.uid())'));
    end if;
    execute ddl;
  end loop;
end
$policy$;
