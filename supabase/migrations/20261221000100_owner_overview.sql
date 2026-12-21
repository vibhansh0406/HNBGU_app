-- Aggregates only. No caller-supplied identifiers, raw user rows or new table privileges.
create or replace function public.campusone_owner_overview()
returns jsonb language plpgsql stable security invoker set search_path = ''
as $$
declare
  snapshot_ms bigint := floor(extract(epoch from statement_timestamp()) * 1000)::bigint;
  today_ist date := (statement_timestamp() at time zone 'Asia/Kolkata')::date;
  start_ms bigint := (extract(epoch from ((today_ist - 29)::timestamp at time zone 'Asia/Kolkata')) * 1000)::bigint;
  result jsonb;
begin
  if auth.uid() is null or not coalesce(public.campusone_is_owner(), false)
     or exists (select 1 from public.profiles where id = auth.uid() and is_suspended) then
    raise exception 'Owner access required' using errcode = '42501';
  end if;

  -- One pass per visible source for the six daily series. Dates are created_at,
  -- not login, read, event start or delivery times. Today is a partial day.
  with activity as (
    select created_at as ms, 1 as kind from public.profiles where created_at between start_ms and snapshot_ms
    union all select created_at, 2 from public.notices where created_at between start_ms and snapshot_ms and not is_hidden
    union all select created_at, 3 from public.study_resources where created_at between start_ms and snapshot_ms and not is_hidden
    union all select created_at, 4 from public.campus_events where created_at between start_ms and snapshot_ms
    union all select created_at, 5 from public.content_reports where created_at between start_ms and snapshot_ms
    union all select created_at, 6 from public.audit_logs where created_at between start_ms and snapshot_ms
  ), daily as (
    select d.i, count(*) filter (where kind=1) as profiles,
           count(*) filter (where kind=2) as notices,
           count(*) filter (where kind=3) as resources,
           count(*) filter (where kind=4) as events,
           count(*) filter (where kind=5) as reports,
           count(*) filter (where kind=6) as audits
    from generate_series(0,29) d(i)
    left join activity a on (a.ms - start_ms) / 86400000 = d.i
    group by d.i
  ), accounts as (
    select count(*) as total, count(*) filter (where onboarding_completed) as onboarded,
           count(*) filter (where is_suspended) as suspended,
           count(*) filter (where role='MODERATOR' and is_moderator_approved and not is_suspended) as moderators,
           count(*) filter (where role='CR' and not is_suspended) as reps
    from public.profiles
  ), queue as (
    select count(*) as pending, count(*) filter (where task_status='UNASSIGNED') as unassigned,
           count(*) filter (where task_status='SUBMITTED') as submitted
    from public.academic_content_review_queue
    where status='PENDING' and task_status <> 'RESOLVED'
  ), runs as (
    select count(*) as total, count(*) filter (where status in ('FAILED','PARTIAL')) as issues,
           coalesce(sum(notifications_failed),0) as failures
    from public.hnbgu_monitor_runs
    where started_at between snapshot_ms - 86400000 and snapshot_ms
  )
  select jsonb_build_object(
    'at_ms',snapshot_ms,'total',accounts.total,'onboarded',accounts.onboarded,
    'suspended',accounts.suspended,'moderators',accounts.moderators,'reps',accounts.reps,
    'roles',(select count(*) from public.role_requests where status='PENDING'),
    'reports',(select count(*) from public.content_reports where status='PENDING'),
    'reviews',queue.pending,'unassigned',queue.unassigned,'submitted',queue.submitted,
    'runs',runs.total,'issues',runs.issues,'failures',runs.failures,
    'days',(select jsonb_agg(jsonb_build_array(profiles,notices,resources,events,reports,audits) order by i) from daily)
  ) into result from accounts, queue, runs;
  return result;
end;
$$;
revoke all on function public.campusone_owner_overview() from public, anon, service_role;
grant execute on function public.campusone_owner_overview() to authenticated;

-- Directory searches run in the caller's RLS context and never read auth.users.
-- Literal substrings keep names, email addresses and punctuation out of SQL patterns.
create or replace function public.campusone_owner_profiles(
  p_query text default '', p_role text default '', p_status text default '', p_after text default ''
)
returns jsonb language plpgsql stable security invoker set search_path = ''
as $$
declare
  term text := lower(btrim(coalesce(p_query,'')));
  cursor_id uuid := nullif(p_after,'')::uuid;
  result jsonb;
begin
  if auth.uid() is null or not coalesce(public.campusone_is_owner(), false)
     or exists (select 1 from public.profiles where id = auth.uid() and is_suspended) then
    raise exception 'Owner access required' using errcode = '42501';
  end if;
  if length(term)>254 or p_status not in ('', 'ACTIVE', 'SUSPENDED') then
    raise exception 'Invalid directory filter' using errcode = '22023';
  end if;
  with matches as (
    select id,full_name,email,role,college_name,course_name,semester,section,is_suspended,
           moderator_scope,created_at,updated_at
      from public.profiles
     where (cursor_id is null or id > cursor_id)
       and (p_role = '' or role = p_role)
       and (p_status = '' or is_suspended = (p_status = 'SUSPENDED'))
       and (term = '' or strpos(lower(full_name),term)>0 or strpos(lower(email),term)>0
            or strpos(lower(college_name),term)>0 or strpos(lower(course_name),term)>0)
     order by id limit 51
  ), page as (select * from matches order by id limit 50)
  select jsonb_build_object(
      'rows',coalesce((select jsonb_agg(to_jsonb(p) order by id) from page p),'[]'::jsonb),
      'more',(select count(*) from matches)>50
  ) into result;
  return result;
end;
$$;
revoke all on function public.campusone_owner_profiles(text,text,text,text) from public, anon, service_role;
grant execute on function public.campusone_owner_profiles(text,text,text,text) to authenticated;
notify pgrst, 'reload schema';
