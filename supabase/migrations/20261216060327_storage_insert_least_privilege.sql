-- CampusOne: scope authenticated storage inserts to the two paths the app writes.
--
-- 20261129041041 limits inserts to resources/%, but notice attachments use
-- notices/<uid>/... and a fresh project rejects them. Keep the existing uploader
-- ownership rules untouched; only widen the insert prefix, matching the path used
-- by CoreCampusRepository.uploadNoticeAttachment.

drop policy if exists "campusone_storage_insert_authenticated" on storage.objects;
drop policy if exists "campusone_storage_insert" on storage.objects;
create policy "campusone_storage_insert" on storage.objects
  for insert to authenticated
  with check (
    bucket_id = 'study-resources'
    and (
      name like 'resources/%'
      or name like ('notices/' || (select auth.uid())::text || '/%')
    )
  );
