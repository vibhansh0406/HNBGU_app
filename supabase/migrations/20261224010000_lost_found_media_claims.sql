-- Lost & Found: photo storage and cross-device claim requests.
--
-- The client already has a photo field and claim UI, but the remote table had
-- neither a photo URL nor the claim message/poster columns, and the update
-- policy only allowed staff to accept/ignore a claim. This migration closes
-- those gaps without changing the existing privacy rule: contact details are
-- only revealed after the poster accepts.

alter table public.lost_found_items
  add column if not exists photo_url text not null default '';

alter table public.lost_found_contact_requests
  add column if not exists item_title text not null default '',
  add column if not exists poster_uid text not null default '',
  add column if not exists message text not null default '',
  add column if not exists revealed_contact_info text;

-- Private bucket for item photos. Paths are scoped to the uploader:
--   lost-found/<auth.uid()>/<sha256>.jpg
insert into storage.buckets (id, name, public)
values ('lost-found', 'lost-found', false)
on conflict (id) do nothing;

drop policy if exists "campusone_lost_found_storage_read" on storage.objects;
create policy "campusone_lost_found_storage_read" on storage.objects
  for select to authenticated
  using (bucket_id = 'lost-found');

drop policy if exists "campusone_lost_found_storage_insert" on storage.objects;
create policy "campusone_lost_found_storage_insert" on storage.objects
  for insert to authenticated
  with check (
    bucket_id = 'lost-found'
    and name like ('lost-found/' || (select auth.uid())::text || '/%')
  );

drop policy if exists "campusone_lost_found_storage_update" on storage.objects;
create policy "campusone_lost_found_storage_update" on storage.objects
  for update to authenticated
  using (
    bucket_id = 'lost-found'
    and (
      owner_id = (select auth.uid())::text
      or public.campusone_is_staff()
    )
  )
  with check (
    bucket_id = 'lost-found'
    and (
      owner_id = (select auth.uid())::text
      or public.campusone_is_staff()
    )
  );

drop policy if exists "campusone_lost_found_storage_delete" on storage.objects;
create policy "campusone_lost_found_storage_delete" on storage.objects
  for delete to authenticated
  using (
    bucket_id = 'lost-found'
    and (
      owner_id = (select auth.uid())::text
      or public.campusone_is_staff()
    )
  );

-- The item poster must be able to accept or ignore a claim on their own item.
drop policy if exists "campusone_update_lost_found_contact_requests" on public.lost_found_contact_requests;
create policy "campusone_update_lost_found_contact_requests" on public.lost_found_contact_requests
  for update to authenticated
  using (
    requester_uid = auth.uid()::text
    or exists (
      select 1 from public.lost_found_items li
      where li.id = item_id and li.poster_uid = auth.uid()::text
    )
    or public.campusone_is_staff()
  )
  with check (
    requester_uid = auth.uid()::text
    or exists (
      select 1 from public.lost_found_items li
      where li.id = item_id and li.poster_uid = auth.uid()::text
    )
    or public.campusone_is_staff()
  );
