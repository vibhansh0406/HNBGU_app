-- Allow a signed-in user to delete only their own inbox notifications.
-- Remote deletion is the source of truth; Android refresh reconciles the local cache.

grant delete on public.notifications to authenticated;

drop policy if exists "notifications_delete_own" on public.notifications;
create policy "notifications_delete_own" on public.notifications
  for delete to authenticated
  using (user_id = auth.uid());
