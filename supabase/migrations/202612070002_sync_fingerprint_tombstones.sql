-- CampusOne: include delete tombstones in the study/community fingerprint.
--
-- Hard deletes leave the source table without the row, so a hash of current
-- rows cannot tell a device that a row disappeared. The tombstone table is
-- trigger-written and has no client grants, so the fingerprint reads it through
-- a narrow security-definer helper that checks the caller's college and returns
-- only a hash. The main fingerprint stays SECURITY INVOKER: RLS still applies to
-- every content table, and this helper exposes no row contents.

create or replace function public.campusone_deleted_content_fingerprint(
  p_section_key text,
  p_college_id text
)
returns text
language sql
stable
security definer
set search_path = pg_catalog, public
as $function$
  select coalesce(md5(string_agg(t::text, '|' order by t.target_type, t.target_id)), 'empty')
  from public.campusone_content_tombstones t
  where auth.uid() is not null
    and exists (
      select 1 from public.profiles p
      where p.id = auth.uid() and p.college_id = p_college_id
    )
    and (
      t.college_id = p_college_id
      or t.section_key = p_section_key
      or t.section_key = 'global'
    );
$function$;

revoke all on function public.campusone_deleted_content_fingerprint(text, text) from public, anon;
grant execute on function public.campusone_deleted_content_fingerprint(text, text) to authenticated;

create or replace function public.campusone_sync_fingerprint(
  p_section_key text,
  p_college_id text default 'hnbgu'
)
returns jsonb
language sql
stable
security invoker
set search_path = pg_catalog, public
as $function$
  select jsonb_build_object(
    'notices', (
      select coalesce(md5(string_agg(t::text, '|' order by t.id)), 'empty')
      from public.notices t
      where t.section_key in (p_section_key, 'global')
    ),
    'assignments', (
      select coalesce(md5(string_agg(t::text, '|' order by t.id)), 'empty')
      from public.assignments t
      where t.section_key in (p_section_key, 'global')
    ),
    'exams', (
      select coalesce(md5(string_agg(t::text, '|' order by t.id)), 'empty')
      from public.exams t
      where t.section_key = p_section_key
    ),
    'study_resources', (
      select coalesce(md5(string_agg(t::text, '|' order by t.id)), 'empty')
      from public.study_resources t
      where t.section_key in (p_section_key, 'global')
    ),
    'campus_events', (
      select coalesce(md5(string_agg(t::text, '|' order by t.id)), 'empty')
      from public.campus_events t
      where t.college_id = p_college_id
    ),
    'lost_found_items', (
      select coalesce(md5(string_agg(t::text, '|' order by t.id)), 'empty')
      from public.lost_found_items t
      where t.college_id = p_college_id
    ),
    'deleted_content', public.campusone_deleted_content_fingerprint(p_section_key, p_college_id)
  );
$function$;

revoke all on function public.campusone_sync_fingerprint(text, text) from public;
revoke all on function public.campusone_sync_fingerprint(text, text) from anon;
grant execute on function public.campusone_sync_fingerprint(text, text) to authenticated;
