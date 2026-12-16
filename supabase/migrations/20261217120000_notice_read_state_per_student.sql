-- Keep notice read state scoped to the authenticated student.
-- Upsert needs UPDATE permission when a row for (notice_id, user_id) already exists.
grant select, insert, update on public.notice_reads to authenticated;

drop policy if exists notice_reads_update on public.notice_reads;
create policy notice_reads_update
  on public.notice_reads
  for update
  to authenticated
  using ((select auth.uid()) = user_id)
  with check ((select auth.uid()) = user_id);

-- The primary key starts with notice_id; this index makes each user's read
-- history efficient to load independently.
create index if not exists notice_reads_user_notice_idx
  on public.notice_reads (user_id, notice_id);

-- Recover existing per-user read information from the notification inbox.
-- This does not delete notices and does not emit push notifications.
insert into public.notice_reads (notice_id, user_id)
select distinct nt.id, n.user_id
from public.notifications n
join public.notices nt on nt.id::text = n.target_id
join public.students s on s.id = n.user_id
where n.target_type = 'NOTICE'
  and n.is_read = true
on conflict (notice_id, user_id) do nothing;
