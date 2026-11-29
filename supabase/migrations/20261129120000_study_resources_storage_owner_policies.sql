-- Security hardening: study-resources bucket (public read stays; writes are scoped).
-- Before: any authenticated user could update/delete ANY object in the bucket.
-- Self-contained: does not depend on helper functions that exist only in schema.sql.
drop policy if exists "campusone_storage_insert" on storage.objects;
create policy "campusone_storage_insert" on storage.objects
  for insert to authenticated
  with check (bucket_id = 'study-resources' and name like 'resources/%');

-- Only the uploader (owner_id) or staff may modify/delete an object.
-- Objects created with the service key (Storage Worker) have no owner => staff only.
drop policy if exists "campusone_storage_update" on storage.objects;
create policy "campusone_storage_update" on storage.objects
  for update to authenticated
  using (bucket_id = 'study-resources' and (owner_id = (select auth.uid())::text or exists (select 1 from public.profiles p where p.id = auth.uid() and p.role in ('SUPER_ADMIN','ADMIN','MODERATOR','CR') and p.is_suspended = false)))
  with check (bucket_id = 'study-resources' and (owner_id = (select auth.uid())::text or exists (select 1 from public.profiles p where p.id = auth.uid() and p.role in ('SUPER_ADMIN','ADMIN','MODERATOR','CR') and p.is_suspended = false)));

drop policy if exists "campusone_storage_delete" on storage.objects;
create policy "campusone_storage_delete" on storage.objects
  for delete to authenticated
  using (bucket_id = 'study-resources' and (owner_id = (select auth.uid())::text or exists (select 1 from public.profiles p where p.id = auth.uid() and p.role in ('SUPER_ADMIN','ADMIN','MODERATOR','CR') and p.is_suspended = false)));
