-- Evaluate caller permission once per statement, preserving the own-profile policy.
alter policy admin_read_profiles on public.profiles using ((select public.campusone_has_permission('VIEW_USERS')));
alter policy own_profile on public.profiles using (id = (select auth.uid()));
-- Avoid repeated stable role checks when scanning hidden notices.
alter policy notices_hold_visibility on public.notices using (
  not is_hidden or (select public.campusone_is_owner())
  or ((select public.campusone_caller_role())='ADMIN'
      and (select public.campusone_has_permission('MODERATE_REPORTS'))
      and exists(select 1 from public.profiles where id=(select auth.uid()) and role='ADMIN' and not coalesce(is_suspended,false)))
  or exists(select 1 from public.profiles where id=(select auth.uid()) and role='MODERATOR' and is_moderator_approved is true and not coalesce(is_suspended,false))
);

-- Only active publishers can create material or stage a GitHub object.
create policy resource_publisher_gate on public.study_resources as restrictive for insert to authenticated
with check (exists (select 1 from public.profiles where id=(select auth.uid())
  and is_suspended is false and (role in ('SUPER_ADMIN','ADMIN','CR') or (role='MODERATOR' and is_moderator_approved is true))));
create policy resource_audience_gate on public.study_resources as restrictive for select to authenticated using (EXISTS ( SELECT 1
   FROM public.profiles p
  WHERE ((p.id = ( SELECT auth.uid() AS uid)) AND p.is_suspended is false AND (p.role <> 'STUDENT' OR study_resources.section_key IN ('global',p.college_id || '_' || p.course_id || '_sem' || p.semester || '_sec' || p.section)) AND ((p.role <> 'STUDENT'::text) OR (NOT (study_resources.audience ?| ARRAY['isEntireUniversity'::text, 'allCampuses'::text, 'campuses'::text, 'allCourses'::text, 'courseIds'::text, 'allSemesters'::text, 'semesters'::text, 'allSections'::text, 'sections'::text])) OR COALESCE(((study_resources.audience ->> 'isEntireUniversity'::text))::boolean, false) OR ((COALESCE(((study_resources.audience ->> 'allCampuses'::text))::boolean, false) OR (COALESCE((study_resources.audience -> 'campuses'::text), '[]'::jsonb) ? p.college_name)) AND (COALESCE(((study_resources.audience ->> 'allCourses'::text))::boolean, false) OR (COALESCE((study_resources.audience -> 'courseIds'::text), '[]'::jsonb) ? p.course_id)) AND (COALESCE(((study_resources.audience ->> 'allSemesters'::text))::boolean, false) OR (EXISTS ( SELECT 1
           FROM jsonb_array_elements_text(COALESCE((study_resources.audience -> 'semesters'::text), '[]'::jsonb)) semester_value(value)
          WHERE (semester_value.value = (p.semester)::text)))) AND (COALESCE(((study_resources.audience ->> 'allSections'::text))::boolean, false) OR (COALESCE((study_resources.audience -> 'sections'::text), '[]'::jsonb) ? upper(p.section))))))));
alter policy storage_objects_read_authorized on public.storage_objects using (owner_id=(select auth.uid()));
create index if not exists resource_section_recent on public.study_resources(section_key,created_at desc);

create function public.campusone_validate_storage_upload() returns trigger language plpgsql security definer set search_path='' as $$
begin
  if new.provider='github' and (
    new.bucket is distinct from 'study-resources' or new.size_bytes not between 1 and 5242880
    or new.provider_namespace is distinct from 'vibhansh0406/campusone-storage-objects'
    or not exists(select 1 from public.profiles p where p.id=new.owner_id and p.is_suspended is false
      and (p.role in ('SUPER_ADMIN','ADMIN','CR') or (p.role='MODERATOR' and p.is_moderator_approved is true)))
  ) then raise exception 'Invalid storage uploader or destination' using errcode='42501'; end if;
  return new;
end;
$$;
revoke all on function public.campusone_validate_storage_upload() from public,anon,authenticated;
create trigger validate_storage_upload before insert on public.storage_objects
for each row execute function public.campusone_validate_storage_upload();

create function public.campusone_check_resource_link() returns trigger language plpgsql security definer set search_path='' as $$
begin
  if new.storage_object_id is not null and not exists(
    select 1 from public.storage_objects o where o.id=new.storage_object_id and o.status='ready'
      and o.owner_id::text=new.uploader_uid and o.bucket='study-resources'
      and o.sha256=new.file_hash and o.size_bytes=new.file_size_bytes
      and (o.provider<>'github' or new.file_url='https://campusone-storage-infrastructure.vvibhansh.workers.dev/v1/objects/'||o.id::text||'/download')
  ) then raise exception 'Invalid study resource object link'; end if;
  return new;
end;
$$;
revoke all on function public.campusone_check_resource_link() from public,anon,authenticated;
create trigger validate_resource_link before insert or update of storage_object_id,file_url,file_hash,file_size_bytes,uploader_uid
on public.study_resources for each row execute function public.campusone_check_resource_link();
