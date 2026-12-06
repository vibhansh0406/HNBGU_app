-- Keep CampusOne attachments private; signed URLs are short-lived capabilities.
update storage.buckets
   set public = false
 where id = 'study-resources';

drop policy if exists "campusone_storage_read" on storage.objects;
drop policy if exists "campusone_storage_read_authenticated" on storage.objects;
create policy "campusone_storage_read_authenticated" on storage.objects
  for select to authenticated
  using (bucket_id = 'study-resources');

notify pgrst, 'reload schema';
