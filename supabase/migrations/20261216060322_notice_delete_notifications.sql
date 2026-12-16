-- Deleting a notice leaves its inbox notifications behind, so tapping a stale
-- notification opens an empty feed. Remove existing dangling rows and keep the
-- inbox in sync for future deletes.

delete from public.notifications n
where n.target_type = 'NOTICE'
  and not exists (
    select 1 from public.notices nt where nt.id::text = n.target_id
  );

create or replace function public.campusone_delete_notice_notifications()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
  delete from public.notifications
  where target_type = 'NOTICE'
    and target_id = old.id::text;
  return old;
end;
$$;

drop trigger if exists notices_delete_notifications on public.notices;
create trigger notices_delete_notifications
after delete on public.notices
for each row execute function public.campusone_delete_notice_notifications();

-- The function is trigger-only and must not be callable through PostgREST.
revoke execute on function public.campusone_delete_notice_notifications()
  from public, anon, authenticated, service_role;
