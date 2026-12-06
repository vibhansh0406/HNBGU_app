-- CampusOne: cheap "has anything changed?" check for the Android sync.
--
-- The app used to re-download notices, assignments, exams, study resources,
-- events and lost & found in full on every app open. It now asks this function
-- first (one tiny request, ~200 bytes) and downloads a table only when its
-- fingerprint differs from the one stored on the device.
--
-- SECURITY INVOKER on purpose: row level security applies exactly as it does
-- for the app's normal selects, so a user only fingerprints rows they can read
-- and learns nothing about rows they cannot.
--
-- Whole-row text is hashed, so inserts, edits AND hard deletes all change the
-- fingerprint. No updated_at / tombstone column is required.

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
    )
  );
$function$;

revoke all on function public.campusone_sync_fingerprint(text, text) from public;
revoke all on function public.campusone_sync_fingerprint(text, text) from anon;
grant execute on function public.campusone_sync_fingerprint(text, text) to authenticated;
