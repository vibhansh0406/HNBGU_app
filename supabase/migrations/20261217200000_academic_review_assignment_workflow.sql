-- Human-in-the-loop workflow for AI extraction failures and ambiguous academic documents.
-- AI proposals stay private until a human has reviewed the source.

alter table public.academic_content_review_queue
  add column if not exists assigned_to uuid references public.profiles(id) on delete set null,
  add column if not exists assigned_by uuid references public.profiles(id) on delete set null,
  add column if not exists assigned_at bigint,
  add column if not exists task_status text not null default 'UNASSIGNED',
  add column if not exists moderator_note text not null default '',
  add column if not exists moderator_response jsonb not null default '{}'::jsonb,
  add column if not exists started_at bigint,
  add column if not exists submitted_at bigint,
  add column if not exists owner_feedback text not null default '',
  add column if not exists resolved_at bigint,
  add column if not exists resolved_by uuid references public.profiles(id) on delete set null;

alter table public.academic_content_review_queue
  drop constraint if exists academic_content_review_task_status_check;
alter table public.academic_content_review_queue
  add constraint academic_content_review_task_status_check
  check (task_status in ('UNASSIGNED', 'ASSIGNED', 'IN_REVIEW', 'SUBMITTED', 'RESOLVED'));

create index if not exists academic_content_review_assignee_idx
  on public.academic_content_review_queue (assigned_to, task_status, created_at desc);

comment on column public.academic_content_review_queue.task_status is
  'Human review workflow state; separate from the AI proposal status in status.';
comment on column public.academic_content_review_queue.moderator_response is
  'Structured human verification notes. This is never auto-published to student-facing tables.';

-- Existing owner policy remains in force. Moderators can only read records
-- explicitly assigned to their own approved, active HNBGU moderator profile.
drop policy if exists academic_content_review_assigned_read
  on public.academic_content_review_queue;
create policy academic_content_review_assigned_read
  on public.academic_content_review_queue
  for select to authenticated
  using (
    assigned_to = (select auth.uid())
    and status = 'PENDING'
    and task_status in ('ASSIGNED', 'IN_REVIEW', 'SUBMITTED')
    and exists (
      select 1
        from public.profiles p
       where p.id = (select auth.uid())
         and p.role = 'MODERATOR'
         and p.is_moderator_approved = true
         and p.is_suspended = false
         and p.college_id = 'hnbgu'
    )
  );

create or replace function public.campusone_assign_academic_review(
  p_review_id text,
  p_moderator_id uuid
) returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_now bigint := (extract(epoch from now()) * 1000)::bigint;
  v_title text;
  v_status text;
  v_task_status text;
  v_moderator_name text;
  v_moderator_scope text;
  v_moderator_college text;
begin
  if not public.campusone_is_owner() then
    raise exception 'Only Super Admin can assign academic review tasks';
  end if;
  if nullif(btrim(coalesce(p_review_id, '')), '') is null or p_moderator_id is null then
    raise exception 'Review item and moderator are required';
  end if;

  select q.extracted_payload ->> 'document_title', q.status, q.task_status
    into v_title, v_status, v_task_status
    from public.academic_content_review_queue q
   where q.id = p_review_id
   for update;
  if not found then
    raise exception 'Academic review item not found';
  end if;
  if v_status <> 'PENDING' or v_task_status = 'RESOLVED' then
    raise exception 'This academic review item is no longer assignable';
  end if;

  select p.full_name, p.course_name, p.college_id
    into v_moderator_name, v_moderator_scope, v_moderator_college
    from public.profiles p
   where p.id = p_moderator_id
     and p.role = 'MODERATOR'
     and p.is_moderator_approved = true
     and p.is_suspended = false;
  if not found then
    raise exception 'Selected moderator is not approved and active';
  end if;
  if v_moderator_college <> 'hnbgu' then
    raise exception 'Moderator belongs to another campus';
  end if;

  update public.academic_content_review_queue
     set assigned_to = p_moderator_id,
         assigned_by = auth.uid(),
         assigned_at = v_now,
         task_status = 'ASSIGNED',
         moderator_note = '',
         moderator_response = '{}'::jsonb,
         started_at = null,
         submitted_at = null,
         owner_feedback = '',
         resolved_at = null,
         resolved_by = null,
         updated_at = v_now
   where id = p_review_id;

  insert into public.notifications (
    id, user_id, type, title, body, target_type, target_id, is_read, created_at
  ) values (
    'academic_review_assigned_' || md5(p_review_id || ':' || p_moderator_id::text),
    p_moderator_id,
    'ACADEMIC_REVIEW',
    'Academic document needs your review',
    coalesce(nullif(v_title, ''), 'Official HNBGU document')
      || ' has been assigned to you. Verify its course, semester and academic details.',
    'ACADEMIC_REVIEW',
    p_review_id,
    false,
    v_now
  )
  on conflict (id) do update
    set is_read = false,
        created_at = excluded.created_at,
        body = excluded.body;

  return jsonb_build_object(
    'ok', true,
    'review_id', p_review_id,
    'assigned_to', p_moderator_id,
    'moderator_name', v_moderator_name,
    'moderator_scope', v_moderator_scope
  );
end;
$$;

create or replace function public.campusone_start_academic_review(
  p_review_id text
) returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_now bigint := (extract(epoch from now()) * 1000)::bigint;
begin
  if auth.uid() is null then
    raise exception 'Sign in is required';
  end if;

  update public.academic_content_review_queue q
     set task_status = 'IN_REVIEW',
         started_at = coalesce(q.started_at, v_now),
         updated_at = v_now
   where q.id = p_review_id
     and q.assigned_to = auth.uid()
     and q.status = 'PENDING'
     and q.task_status in ('ASSIGNED', 'IN_REVIEW')
     and exists (
       select 1 from public.profiles p
        where p.id = auth.uid()
          and p.role = 'MODERATOR'
          and p.is_moderator_approved = true
          and p.is_suspended = false
          and p.college_id = 'hnbgu'
     );

  if not found then
    raise exception 'This task is not assigned to your approved moderator account';
  end if;
  return jsonb_build_object('ok', true, 'task_status', 'IN_REVIEW');
end;
$$;

create or replace function public.campusone_submit_academic_review(
  p_review_id text,
  p_moderator_note text,
  p_moderator_response jsonb default '{}'::jsonb
) returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_now bigint := (extract(epoch from now()) * 1000)::bigint;
  v_title text;
  v_moderator_name text;
  v_owner_id uuid := 'b2b52ade-0fcc-4e1d-9c39-ca284789c960'::uuid;
begin
  if auth.uid() is null then
    raise exception 'Sign in is required';
  end if;
  if length(btrim(coalesce(p_moderator_note, ''))) < 8 then
    raise exception 'Add a useful verification note before submitting';
  end if;
  if pg_catalog.jsonb_typeof(coalesce(p_moderator_response, '{}'::jsonb)) <> 'object' then
    raise exception 'Moderator response must be a JSON object';
  end if;
  if pg_catalog.octet_length(coalesce(p_moderator_response, '{}'::jsonb)::text) > 12000 then
    raise exception 'Moderator response is too large';
  end if;

  select q.extracted_payload ->> 'document_title'
    into v_title
    from public.academic_content_review_queue q
   where q.id = p_review_id
     and q.assigned_to = auth.uid()
     and q.status = 'PENDING'
     and q.task_status in ('ASSIGNED', 'IN_REVIEW')
   for update;
  if not found then
    raise exception 'This review task is no longer assigned to you';
  end if;

  select p.full_name into v_moderator_name
    from public.profiles p
   where p.id = auth.uid()
     and p.role = 'MODERATOR'
     and p.is_moderator_approved = true
     and p.is_suspended = false
     and p.college_id = 'hnbgu';
  if not found then
    raise exception 'Approved moderator access is required';
  end if;

  update public.academic_content_review_queue
     set task_status = 'SUBMITTED',
         moderator_note = left(btrim(p_moderator_note), 4000),
         moderator_response = coalesce(p_moderator_response, '{}'::jsonb),
         submitted_at = v_now,
         updated_at = v_now
   where id = p_review_id;

  insert into public.notifications (
    id, user_id, type, title, body, target_type, target_id, is_read, created_at
  ) values (
    'academic_review_submitted_' || md5(p_review_id || ':' || v_now::text),
    v_owner_id,
    'ACADEMIC_REVIEW',
    'Moderator review submitted',
    coalesce(nullif(v_moderator_name, ''), 'A moderator') || ' submitted verification for '
      || coalesce(nullif(v_title, ''), 'an academic document') || '.',
    'ACADEMIC_REVIEW',
    p_review_id,
    false,
    v_now
  );

  return jsonb_build_object('ok', true, 'task_status', 'SUBMITTED');
end;
$$;

create or replace function public.campusone_resolve_academic_review(
  p_review_id text,
  p_owner_feedback text default ''
) returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_now bigint := (extract(epoch from now()) * 1000)::bigint;
  v_moderator_id uuid;
  v_title text;
begin
  if not public.campusone_is_owner() then
    raise exception 'Only Super Admin can resolve academic review tasks';
  end if;

  update public.academic_content_review_queue q
     set task_status = 'RESOLVED',
         owner_feedback = left(btrim(coalesce(p_owner_feedback, '')), 2000),
         resolved_at = v_now,
         resolved_by = auth.uid(),
         updated_at = v_now
   where q.id = p_review_id
     and q.status = 'PENDING'
     and q.task_status in ('ASSIGNED', 'IN_REVIEW', 'SUBMITTED')
   returning q.assigned_to, q.extracted_payload ->> 'document_title'
        into v_moderator_id, v_title;

  if not found then
    raise exception 'Academic review task is not open';
  end if;

  if v_moderator_id is not null then
    insert into public.notifications (
      id, user_id, type, title, body, target_type, target_id, is_read, created_at
    ) values (
      'academic_review_resolved_' || md5(p_review_id || ':' || v_now::text),
      v_moderator_id,
      'ACADEMIC_REVIEW',
      'Academic review task closed',
      coalesce(nullif(v_title, ''), 'Your reviewed document') || ' has been closed by Super Admin. '
        || coalesce(nullif(left(btrim(p_owner_feedback), 700), ''), 'No additional feedback was added.'),
      'ACADEMIC_REVIEW',
      p_review_id,
      false,
      v_now
    );
  end if;

  return jsonb_build_object('ok', true, 'task_status', 'RESOLVED');
end;
$$;

revoke all on function public.campusone_assign_academic_review(text, uuid) from public, anon;
revoke all on function public.campusone_start_academic_review(text) from public, anon;
revoke all on function public.campusone_submit_academic_review(text, text, jsonb) from public, anon;
revoke all on function public.campusone_resolve_academic_review(text, text) from public, anon;

grant execute on function public.campusone_assign_academic_review(text, uuid) to authenticated;
grant execute on function public.campusone_start_academic_review(text) to authenticated;
grant execute on function public.campusone_submit_academic_review(text, text, jsonb) to authenticated;
grant execute on function public.campusone_resolve_academic_review(text, text) to authenticated;

notify pgrst, 'reload schema';
