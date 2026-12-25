-- Consolidate overlapping permissive RLS policies flagged by the Supabase
-- performance advisor (multiple_permissive_policies): 15 warnings across
-- 9 public tables.
--
-- Every affected table had two or more PERMISSIVE policies evaluated for the
-- same role + command (or an ALL policy overlapping command-specific ones).
-- Postgres ORs permissive policies, so this migration merges each set into one
-- policy per role + command using the exact OR of the previous expressions.
-- RESTRICTIVE policies are untouched.
--
-- Also corrects campusone_prune_monitor_runs() default retention from 14 to
-- 45 days, matching the summary window used by scripts/hnbgu_monitor.py.

create or replace function public.campusone_prune_monitor_runs(p_days integer default 45)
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
    p_days := 45;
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

drop table if exists pg_temp._campusone_policy_snapshot_20261225;
drop table if exists pg_temp._campusone_policy_plan_20261225;

-- Snapshot every source policy before dropping anything: shared ALL policies
-- (e.g. attendance_write) feed several command-specific replacements.
create temporary table _campusone_policy_snapshot_20261225 as
select schemaname, tablename, policyname, permissive, roles, cmd, qual, with_check
from pg_policies
where schemaname = 'public'
  and tablename in (
    'academic_content_review_queue','attendance','audit_logs','courses',
    'device_tokens','moderators','notices','role_requests','students'
  );

create temporary table _campusone_policy_plan_20261225 as
select * from (values
  -- merge two SELECT policies; keep the owner_read name (existing checks use it)
  ('academic_content_review_queue','academic_content_review_owner_read','SELECT',
    array['academic_content_review_assigned_read','academic_content_review_owner_read'],
    array[]::text[]),
  -- split ALL policy into INSERT/UPDATE/DELETE; attendance_select stays as is
  ('attendance','attendance_insert','INSERT', array[]::text[], array['attendance_write']),
  ('attendance','attendance_update','UPDATE', array['attendance_write'], array['attendance_write']),
  ('attendance','attendance_delete','DELETE', array['attendance_write'], array[]::text[]),
  -- merge two SELECT policies
  ('audit_logs','audit_logs_read','SELECT', array['admin_read_audit_logs','own_audit_logs'], array[]::text[]),
  -- split ALL policy; courses_select (public, true) stays and subsumes SELECT
  ('courses','courses_insert','INSERT', array[]::text[], array['courses_write']),
  ('courses','courses_update','UPDATE', array['courses_write'], array['courses_write']),
  ('courses','courses_delete','DELETE', array['courses_write'], array[]::text[]),
  -- admin_all overlaps every own_* command policy; merge per command
  ('device_tokens','device_tokens_select','SELECT', array['device_tokens_own_select','device_tokens_admin_all'], array[]::text[]),
  ('device_tokens','device_tokens_insert','INSERT', array[]::text[], array['device_tokens_own_insert','device_tokens_admin_all']),
  ('device_tokens','device_tokens_update','UPDATE', array['device_tokens_own_update','device_tokens_admin_all'], array['device_tokens_own_update','device_tokens_admin_all']),
  ('device_tokens','device_tokens_delete','DELETE', array['device_tokens_own_delete','device_tokens_admin_all'], array[]::text[]),
  -- split ALL policy; campusone_moderators_read (true) stays and subsumes SELECT
  ('moderators','campusone_moderators_insert','INSERT', array[]::text[], array['campusone_staff_write_moderators']),
  ('moderators','campusone_moderators_update','UPDATE', array['campusone_staff_write_moderators'], array['campusone_staff_write_moderators']),
  ('moderators','campusone_moderators_delete','DELETE', array['campusone_staff_write_moderators'], array[]::text[]),
  -- merge moderator_manage + owner_manage + command-specific policies per command
  ('notices','notices_select_unified','SELECT', array['notices_select_unified','notices_moderator_manage','notices_owner_manage'], array[]::text[]),
  ('notices','notices_insert_scoped','INSERT', array[]::text[], array['notices_cr_insert_section','notices_moderator_manage','notices_owner_manage']),
  ('notices','notices_update_scoped','UPDATE', array['notices_cr_update_own_section','notices_moderator_manage','notices_owner_manage'], array['notices_cr_update_own_section','notices_moderator_manage','notices_owner_manage']),
  ('notices','notices_delete_scoped','DELETE', array['notices_cr_delete_own_section','notices_delete_moderators','notices_moderator_manage','notices_owner_manage'], array[]::text[]),
  -- merge two SELECT policies
  ('role_requests','role_requests_select','SELECT', array['admin_read_role_requests','own_role_requests_select'], array[]::text[]),
  -- merge students_admin_read into students_select (students_update stays)
  ('students','students_select','SELECT', array['students_admin_read','students_select'], array[]::text[])
) as plan(tbl, target, cmd, using_srcs, check_srcs);

do $migration$
declare
  spec record;
  v_using text;
  v_check text;
  v_drop text;
  v_sql text;
  v_remaining int;
begin
  for spec in select * from _campusone_policy_plan_20261225 loop
    -- Idempotent re-run: if every other source is gone and the target already
    -- exists, this spec was already consolidated.
    select count(*) into v_remaining
      from _campusone_policy_snapshot_20261225 s
     where s.tablename = spec.tbl
       and s.policyname::text = any(spec.using_srcs || spec.check_srcs)
       and s.policyname <> spec.target;
    if v_remaining = 0 and exists (
      select 1 from _campusone_policy_snapshot_20261225 t
       where t.tablename = spec.tbl and t.policyname = spec.target and t.cmd = spec.cmd
    ) then
      continue;
    end if;

    select string_agg('(' || s.qual || ')', ' or '
                      order by array_position(spec.using_srcs, s.policyname::text))
      into v_using
      from _campusone_policy_snapshot_20261225 s
     where s.tablename = spec.tbl
       and s.permissive = 'PERMISSIVE'
       and s.policyname::text = any(spec.using_srcs)
       and s.qual is not null;

    select string_agg('(' || s.with_check || ')', ' or '
                      order by array_position(spec.check_srcs, s.policyname::text))
      into v_check
      from _campusone_policy_snapshot_20261225 s
     where s.tablename = spec.tbl
       and s.permissive = 'PERMISSIVE'
       and s.policyname::text = any(spec.check_srcs)
       and s.with_check is not null;

    for v_drop in
      select distinct s.policyname::text
        from _campusone_policy_snapshot_20261225 s
       where s.tablename = spec.tbl
         and s.policyname::text = any(spec.using_srcs || spec.check_srcs)
    loop
      execute format('drop policy if exists %I on public.%I', v_drop, spec.tbl);
    end loop;

    if v_using is null and v_check is null then
      raise exception 'policy consolidation: no source policies found for %.%', spec.tbl, spec.target;
    end if;

    v_sql := format('create policy %I on public.%I as permissive for %s to authenticated',
                    spec.target, spec.tbl, lower(spec.cmd));
    if v_using is not null then
      v_sql := v_sql || format(' using (%s)', v_using);
    end if;
    if v_check is not null then
      v_sql := v_sql || format(' with check (%s)', v_check);
    end if;
    execute v_sql;
  end loop;
end
$migration$;

drop table if exists pg_temp._campusone_policy_snapshot_20261225;
drop table if exists pg_temp._campusone_policy_plan_20261225;
