-- Restrict study-resource object reads to signed-in users.
--
-- The bucket was created with public = false, but the read policy had no role
-- restriction, so anon requests could still read objects through the storage
-- API. The app requires Google sign-in before any study screen, so scoping
-- reads to authenticated users does not remove an in-app capability.
--
-- Storage Worker uploads use the service role, which bypasses RLS.

drop policy if exists "campusone_storage_read" on storage.objects;
create policy "campusone_storage_read" on storage.objects
  for select to authenticated
  using (bucket_id = 'study-resources');
