-- CampusOne backend performance pass (applied to production 2026-12-22).
--
-- 1. campusone_sync_fingerprint / campusone_deleted_content_fingerprint:
--    was md5(string_agg(md5(full-row text))) over every synced table on every
--    app open. Now count + sum/max(updated_at) aggregates (same jsonb shape,
--    SECURITY INVOKER/DEFINER and auth checks unchanged).
-- 2. notices/profiles SELECT policy consolidation (textual OR of the exact
--    production quals, semantics unchanged) + auth.uid() initplan wrap on
--    owner_security_alerts.
-- 3. Covering indexes for the fingerprint aggregates + FK indexes flagged
--    by the Supabase performance linter.
-- 4. pg_cron retention: monitor run tables are written every 20 minutes by
--    the GitHub Actions monitor and grew unbounded; read notifications are
--    pruned after 90 days.
-- All statements are idempotent (the migrate workflow re-runs every file).

create or replace function public.campusone_deleted_content_fingerprint(p_section_key text, p_college_id text)
returns text
language sql stable security definer
set search_path to 'pg_catalog','public'
as $f$
  select case when count(*) = 0 then 'empty'
    else md5(count(*)::text || ':' || coalesce(sum(t.deleted_at),0)::text || ':' || coalesce(sum(hashtext(t.target_type || ':' || t.target_id)),0)::text)
  end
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
$f$;

create or replace function public.campusone_sync_fingerprint(p_section_key text, p_college_id text)
returns jsonb
language sql stable
set search_path to 'pg_catalog','public'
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

-- Consolidate duplicate permissive SELECT policies (OR of exact production quals).
do $$
declare q1 text; q2 text;
begin
  select qual into q1 from pg_policies where schemaname='public' and tablename='notices' and policyname='notices_approved_moderator_global_auto_select';
  select qual into q2 from pg_policies where schemaname='public' and tablename='notices' and policyname='notices_select_scoped';
  if q1 is not null and q2 is not null then
    execute format('create policy notices_select_unified on public.notices for select to authenticated using ((%s) or (%s))', q1, q2);
    execute 'drop policy notices_approved_moderator_global_auto_select on public.notices';
    execute 'drop policy notices_select_scoped on public.notices';
  end if;
  select qual into q1 from pg_policies where schemaname='public' and tablename='profiles' and policyname='own_profile';
  select qual into q2 from pg_policies where schemaname='public' and tablename='profiles' and policyname='admin_read_profiles';
  if q1 is not null and q2 is not null then
    execute format('create policy profiles_select_unified on public.profiles for select to authenticated using ((%s) or (%s))', q1, q2);
    execute 'drop policy own_profile on public.profiles';
    execute 'drop policy admin_read_profiles on public.profiles';
  end if;
end $$;

-- InitPlan wrap for auth.uid() in the owner alerts read policy.
do $$
declare r record; q text;
begin
  select * into r from pg_policies where schemaname='public' and tablename='owner_security_alerts' and policyname='owner_security_alerts_read';
  if r.policyname is not null then
    q := replace(r.qual, 'auth.uid()', '(select auth.uid())');
    execute 'drop policy owner_security_alerts_read on public.owner_security_alerts';
    execute format('create policy owner_security_alerts_read on public.owner_security_alerts for %s to %s using (%s)', r.cmd, array_to_string(r.roles, ','), q);
  end if;
end $$;

-- FK indexes flagged by the performance linter.
create index if not exists idx_review_queue_assigned_by on public.academic_content_review_queue(assigned_by);
create index if not exists idx_review_queue_resolved_by on public.academic_content_review_queue(resolved_by);
create index if not exists idx_attendance_marked_by on public.attendance(marked_by);
create index if not exists idx_community_comments_author_uid on public.community_comments(author_uid);
create index if not exists idx_community_likes_user_id on public.community_likes(user_id);
create index if not exists idx_ea_submissions_invite_id on public.ea_submissions(invite_id);
create index if not exists idx_ea_submissions_session_id on public.ea_submissions(session_id);
create index if not exists idx_notices_posted_by on public.notices(posted_by);
create index if not exists idx_role_permissions_permission on public.role_permissions(permission);

-- Covering indexes for the fingerprint aggregates above.
create index if not exists idx_notices_section_updated on public.notices(section_key, updated_at);
create index if not exists idx_assignments_section_updated on public.assignments(section_key, updated_at);
create index if not exists idx_exams_section_updated on public.exams(section_key, updated_at);
create index if not exists idx_study_resources_section_updated on public.study_resources(section_key, updated_at);
create index if not exists idx_campus_events_college_updated on public.campus_events(college_id, updated_at);
create index if not exists idx_lost_found_college_updated on public.lost_found_items(college_id, updated_at);
create index if not exists idx_tombstones_college_deleted on public.campusone_content_tombstones(college_id, deleted_at);

-- Retention (monitor writes every 20 minutes; cap growth at 30 days).
select cron.schedule('campusone-monitor-retention', '17 3 * * *', $$delete from public.hnbgu_monitor_run_events where created_at < (extract(epoch from now())*1000)::bigint - 2592000000; delete from public.hnbgu_monitor_run_items where created_at < (extract(epoch from now())*1000)::bigint - 2592000000;$$);
select cron.schedule('campusone-notifications-retention', '23 3 * * *', $$delete from public.notifications where is_read and created_at < (extract(epoch from now())*1000)::bigint - 7776000000;$$);
