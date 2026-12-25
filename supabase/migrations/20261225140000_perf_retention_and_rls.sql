
-- Permanent load fixes:
-- 1) Bound the monitor telemetry tables, which grew without limit.
-- 2) Tune autovacuum on the insert-heavy tables so dead tuples do not pile up.
-- 3) Make the two flagged RLS policies evaluate auth helpers once per query
--    instead of once per row (Supabase lint auth_rls_initplan).

create index if not exists hnbgu_monitor_runs_started_idx
  on public.hnbgu_monitor_runs (started_at);

create or replace function public.campusone_prune_monitor_runs(p_days integer default 14)
returns integer
language plpgsql
security definer
set search_path = public
as $fn$
declare
  deleted_count integer;
  cutoff bigint;
begin
  if p_days is null or p_days < 1 then
    p_days := 14;
  end if;
  cutoff := (extract(epoch from now()) * 1000)::bigint - (p_days::bigint * 86400000);
  -- Children (run_items, run_events) cascade from this delete.
  delete from public.hnbgu_monitor_runs where started_at < cutoff;
  get diagnostics deleted_count = row_count;
  return deleted_count;
end;
$fn$;

revoke all on function public.campusone_prune_monitor_runs(integer) from public, anon, authenticated;
grant execute on function public.campusone_prune_monitor_runs(integer) to service_role;

alter table public.hnbgu_monitor_run_events set (
  autovacuum_vacuum_scale_factor = 0.05,
  autovacuum_analyze_scale_factor = 0.02
);
alter table public.hnbgu_monitor_run_items set (
  autovacuum_vacuum_scale_factor = 0.05,
  autovacuum_analyze_scale_factor = 0.02
);
alter table public.hnbgu_monitor_runs set (
  autovacuum_vacuum_scale_factor = 0.05,
  autovacuum_analyze_scale_factor = 0.02
);

alter policy "campusone_insert_class_status_events" on public.class_status_events
  with check (
    created_by = (select auth.uid())
    and (select public.campusone_has_permission('MANAGE_CLASS_STATUS'::text))
    and (
      (select public.campusone_is_owner())
      or (select public.campusone_caller_role()) in ('ADMIN', 'MODERATOR')
      or section_key = (select public.campusone_own_section_key())
    )
  );

alter policy "campusone_update_lost_found_contact_requests" on public.lost_found_contact_requests
  using (
    requester_uid = ((select auth.uid())::text)
    or exists (
      select 1 from public.lost_found_items li
      where li.id = lost_found_contact_requests.item_id
        and li.poster_uid = ((select auth.uid())::text)
    )
    or (select public.campusone_is_staff())
  )
  with check (
    requester_uid = ((select auth.uid())::text)
    or exists (
      select 1 from public.lost_found_items li
      where li.id = lost_found_contact_requests.item_id
        and li.poster_uid = ((select auth.uid())::text)
    )
    or (select public.campusone_is_staff())
  );
