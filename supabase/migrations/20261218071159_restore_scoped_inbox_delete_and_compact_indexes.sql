-- Restore the Android delete operation. Only the signed-in user can remove an inbox row.
do $guard$
begin
  if not (select relrowsecurity from pg_class where oid='public.notifications'::regclass) then
    raise exception 'Notification RLS must be enabled';
  end if;
end
$guard$;
alter policy notifications_delete_own on public.notifications
  to authenticated using (user_id = (select auth.uid()));
grant delete on public.notifications to authenticated;

-- Support newest-first inbox pages independently of read state. Keep the same
-- number of indexes on this high-volume table. The leading user_id also handles
-- per-user mark-all-read without reindexing is_read on each update.
create index if not exists campusone_inbox_recent on public.notifications(user_id, created_at desc);
drop index if exists public.notifications_user_idx;

-- Existing (user_id,notice_id) btree covers these lookups.
do $index$
begin
  if to_regclass('public.notice_reads_user_notice_idx') is not null then
    drop index if exists public.idx_notice_reads_user;
  end if;
end
$index$;
