-- The existing RLS policies are the authorization boundary.
-- Read-only RPC: exact visible pending counts and bounded stable keyset page.
create index if not exists academic_review_pending_page_idx
  on public.academic_content_review_queue (created_at desc, id desc)
  where status = 'PENDING' and task_status <> 'RESOLVED';

create index if not exists academic_review_assigned_page_idx
  on public.academic_content_review_queue (assigned_to, created_at desc, id desc)
  where status = 'PENDING' and task_status <> 'RESOLVED';

create or replace function public.campusone_academic_review_page(
    p_assigned_only boolean default false,
    p_limit integer default 24,
    p_before_created_at bigint default null,
    p_before_id text default null
) returns jsonb
language plpgsql
stable
security invoker
set search_path = ''
as $$
declare
  v_uid uuid := auth.uid();
  v_limit integer := greatest(1, least(coalesce(p_limit, 24), 60));
  v_result jsonb;
begin
  if v_uid is null or p_assigned_only is null then
    raise exception 'Academic review access required' using errcode = '42501';
  end if;
  if p_assigned_only then
    if not exists (
      select 1 from public.profiles p
      where p.id = v_uid and p.role = 'MODERATOR'
        and p.is_moderator_approved and not p.is_suspended and p.college_id = 'hnbgu'
    ) then
      raise exception 'Assigned moderator access required' using errcode = '42501';
    end if;
  elsif not coalesce(public.campusone_is_owner(), false) then
    raise exception 'Owner access required' using errcode = '42501';
  end if;
  if (p_before_created_at is null) <> (p_before_id is null)
      or p_before_id = '' then
    raise exception 'Invalid review cursor' using errcode = '22023';
  end if;

  -- Count only authorized pending rows. RLS applies to both independent scans.
  with counts as (
    select count(*) as total,
      count(*) filter (where task_status = 'UNASSIGNED') as unassigned,
      count(*) filter (where task_status in ('ASSIGNED', 'IN_REVIEW')) as in_progress,
      count(*) filter (where task_status = 'SUBMITTED') as submitted
    from public.academic_content_review_queue
    where status = 'PENDING' and task_status <> 'RESOLVED'
      and (not p_assigned_only or assigned_to = v_uid)
  ), candidates as (
    select q.*
    from public.academic_content_review_queue q
    where q.status = 'PENDING' and q.task_status <> 'RESOLVED'
      and (not p_assigned_only or q.assigned_to = v_uid)
      and (p_before_created_at is null or (q.created_at, q.id) < (p_before_created_at, p_before_id))
    order by q.created_at desc, q.id desc
    limit v_limit + 1
  ), page as (
    select * from candidates order by created_at desc, id desc limit v_limit
  )
  select jsonb_build_object(
    'total', counts.total, 'unassigned', counts.unassigned,
    'in_progress', counts.in_progress, 'submitted', counts.submitted,
    'has_more', (select count(*) > v_limit from candidates),
    'rows', coalesce((select jsonb_agg(to_jsonb(page) order by page.created_at desc, page.id desc) from page), '[]'::jsonb)
  ) into v_result from counts;

  return v_result;
end;
$$;

revoke all on function public.campusone_academic_review_page(boolean, integer, bigint, text)
  from public, anon, service_role;
grant execute on function public.campusone_academic_review_page(boolean, integer, bigint, text)
  to authenticated;
