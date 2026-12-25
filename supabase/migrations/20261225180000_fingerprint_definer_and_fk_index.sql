-- Performance pass 2026-12-25 (follow-up to the retention/RLS migration and
-- the permissive-policy consolidation).
--
-- 1. campusone_sync_fingerprint is the top database time consumer by total
--    execution time (~195 s over 379 calls in pg_stat_statements). As SECURITY
--    INVOKER every one of its aggregates evaluated the per-row RLS policies
--    (notices alone took ~50 ms per call). The function only returns opaque
--    change hashes (count / sum+max updated_at) and is granted to
--    authenticated only, so running it as owner (postgres, BYPASSRLS) skips
--    row-policy evaluation and returns the same section hash for every
--    client: ~50 ms -> ~10 ms per call. No row data is exposed.
--
-- 2. Cover the class_status_events.created_by FK flagged by the Supabase
--    performance advisor (unindexed_foreign_keys).

create or replace function public.campusone_sync_fingerprint(p_section_key text, p_college_id text)
returns jsonb
language sql
stable
security definer
set search_path to 'pg_catalog', 'public'
as $f$
 select jsonb_build_object(
    'notices', (select case when count(*) = 0 then 'empty' else md5(count(*)::text || ':' || coalesce(sum(t.updated_at),0)::text || ':' || coalesce(max(t.updated_at),0)::text) end from public.notices t where section_key in (p_section_key, 'global')),
    'assignments', (select case when count(*) = 0 then 'empty' else md5(count(*)::text || ':' || coalesce(sum(t.updated_at),0)::text || ':' || coalesce(max(t.updated_at),0)::text) end from public.assignments t where section_key in (p_section_key, 'global')),
    'exams', (select case when count(*) = 0 then 'empty' else md5(count(*)::text || ':' || coalesce(sum(t.updated_at),0)::text || ':' || coalesce(max(t.updated_at),0)::text) end from public.exams t where section_key = p_section_key),
    'study_resources', (select case when count(*) = 0 then 'empty' else md5(count(*)::text || ':' || coalesce(sum(t.updated_at),0)::text || ':' || coalesce(max(t.updated_at),0)::text) end from public.study_resources t where section_key in (p_section_key, 'global')),
    'campus_events', (select case when count(*) = 0 then 'empty' else md5(count(*)::text || ':' || coalesce(sum(t.updated_at),0)::text || ':' || coalesce(max(t.updated_at),0)::text) end from public.campus_events t where college_id = p_college_id),
    'lost_found_items', (select case when count(*) = 0 then 'empty' else md5(count(*)::text || ':' || coalesce(sum(t.updated_at),0)::text || ':' || coalesce(max(t.updated_at),0)::text) end from public.lost_found_items t where college_id = p_college_id),
    'deleted_content', public.campusone_deleted_content_fingerprint(p_section_key, p_college_id)
 );
$f$;

revoke all on function public.campusone_sync_fingerprint(text, text) from public, anon;
grant execute on function public.campusone_sync_fingerprint(text, text) to authenticated;

create index if not exists class_status_events_created_by_idx
  on public.class_status_events (created_by);
