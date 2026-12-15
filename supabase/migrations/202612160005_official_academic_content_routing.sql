-- Official HNBGU academic content routing with source-level idempotency.
-- Only the monitor's service-role client may publish these records.
-- Revisions replace the prior document's structured rows atomically.
alter table public.assignments
  add column if not exists source_document_key text,
  add column if not exists source_item_key text,
  add column if not exists source_url text not null default '',
  add column if not exists source_hash text not null default '',
  add column if not exists is_official boolean not null default false,
  add column if not exists extraction_confidence numeric(4,3);

alter table public.exams
  add column if not exists audience jsonb not null default '{"isEntireUniversity":false,"allCampuses":false,"campuses":[],"allCourses":false,"courseIds":[],"allSemesters":false,"semesters":[],"allSections":false,"sections":[]}'::jsonb,
  add column if not exists source_document_key text,
  add column if not exists source_item_key text,
  add column if not exists source_url text not null default '',
  add column if not exists source_hash text not null default '',
  add column if not exists is_official boolean not null default false,
  add column if not exists extraction_confidence numeric(4,3);

alter table public.syllabus_topics
  add column if not exists audience jsonb not null default '{"isEntireUniversity":false,"allCampuses":false,"campuses":[],"allCourses":false,"courseIds":[],"allSemesters":false,"semesters":[],"allSections":false,"sections":[]}'::jsonb,
  add column if not exists source_document_key text,
  add column if not exists source_item_key text,
  add column if not exists source_url text not null default '',
  add column if not exists source_hash text not null default '',
  add column if not exists is_official boolean not null default false,
  add column if not exists extraction_confidence numeric(4,3);

create unique index if not exists assignments_source_item_key_uidx
  on public.assignments(source_item_key) where source_item_key is not null;
create unique index if not exists exams_source_item_key_uidx
  on public.exams(source_item_key) where source_item_key is not null;
create unique index if not exists syllabus_topics_source_item_key_uidx
  on public.syllabus_topics(source_item_key) where source_item_key is not null;

create table if not exists public.academic_content_review_queue (
  id text primary key,
  source_document_key text not null,
  source_url text not null default '',
  source_hash text not null default '',
  proposed_category text not null,
  confidence numeric(4,3) not null default 0,
  reason text not null default '',
  extracted_payload jsonb not null default '{}'::jsonb,
  status text not null default 'PENDING' check (status in ('PENDING','APPROVED','REJECTED','PUBLISHED')),
  created_at bigint not null default (extract(epoch from now()) * 1000)::bigint,
  updated_at bigint not null default (extract(epoch from now()) * 1000)::bigint
);
create index if not exists academic_content_review_queue_status_idx
  on public.academic_content_review_queue(status, created_at desc);
alter table public.academic_content_review_queue enable row level security;
revoke all on public.academic_content_review_queue from anon, authenticated;
grant all on public.academic_content_review_queue to service_role;

create or replace function public.campusone_publish_academic_content(
  p_source_document_key text,
  p_assignments jsonb default '[]'::jsonb,
  p_exams jsonb default '[]'::jsonb,
  p_syllabus_topics jsonb default '[]'::jsonb
) returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_assignments integer := 0;
  v_exams integer := 0;
  v_topics integer := 0;
begin
  if p_source_document_key is null or length(trim(p_source_document_key)) = 0 then
    raise exception 'Source document key is required';
  end if;

  -- Replace the structured records for this source as one transaction. This
  -- removes stale assignments/exams/topics when an official PDF is revised.
  delete from public.assignments where source_document_key = p_source_document_key;
  delete from public.exams where source_document_key = p_source_document_key;
  delete from public.syllabus_topics where source_document_key = p_source_document_key;

  update public.academic_content_review_queue
     set status = 'REJECTED',
         reason = 'Superseded by a newer validated version of the official source.',
         updated_at = (extract(epoch from now())*1000)::bigint
   where source_document_key = p_source_document_key and status = 'PENDING';

  if jsonb_typeof(coalesce(p_assignments,'[]'::jsonb)) <> 'array'
     or jsonb_typeof(coalesce(p_exams,'[]'::jsonb)) <> 'array'
     or jsonb_typeof(coalesce(p_syllabus_topics,'[]'::jsonb)) <> 'array' then
    raise exception 'Academic content payloads must be JSON arrays';
  end if;

  if jsonb_array_length(coalesce(p_assignments,'[]'::jsonb)) > 100
     or jsonb_array_length(coalesce(p_exams,'[]'::jsonb)) > 200
     or jsonb_array_length(coalesce(p_syllabus_topics,'[]'::jsonb)) > 500 then
    raise exception 'Academic content batch exceeds safe limits';
  end if;

  insert into public.assignments (
    id, section_key, subject_id, subject_tag, title, description, priority,
    due_date_epoch_millis, due_date_formatted, reminder_enabled,
    remind_1_day_before, remind_2_hours_before, is_completed,
    is_shared_by_cr_or_teacher, is_added_to_personal_list, author_name,
    is_synced, created_at, updated_at, audience,
    source_document_key, source_item_key, source_url, source_hash,
    is_official, extraction_confidence
  )
  select
    x.id, 'global', coalesce(x.subject_id,''), coalesce(x.subject_tag,''),
    x.title, coalesce(x.description,''), 'MEDIUM',
    x.due_date_epoch_millis, x.due_date_formatted, true, true, true,
    false, true, true, 'HNBGU Official Source', true,
    (extract(epoch from now())*1000)::bigint,
    (extract(epoch from now())*1000)::bigint,
    x.audience, x.source_document_key, x.source_item_key, x.source_url,
    x.source_hash, true, x.confidence
  from jsonb_to_recordset(coalesce(p_assignments,'[]'::jsonb)) as x(
    id text, subject_id text, subject_tag text, title text, description text,
    due_date_epoch_millis bigint, due_date_formatted text, audience jsonb,
    source_document_key text, source_item_key text, source_url text,
    source_hash text, confidence numeric
  )
  where x.id is not null and x.title is not null and length(trim(x.title)) > 2
    and x.due_date_epoch_millis > 0 and x.confidence >= 0.90
    and x.source_item_key is not null and x.audience is not null
  on conflict (source_item_key) where source_item_key is not null
  do update set
    title=excluded.title, description=excluded.description,
    due_date_epoch_millis=excluded.due_date_epoch_millis,
    due_date_formatted=excluded.due_date_formatted,
    subject_id=excluded.subject_id, subject_tag=excluded.subject_tag,
    audience=excluded.audience, source_hash=excluded.source_hash,
    extraction_confidence=excluded.extraction_confidence,
    updated_at=(extract(epoch from now())*1000)::bigint;
  get diagnostics v_assignments = row_count;

  insert into public.exams (
    id, section_key, subject_id, subject_name, subject_code, exam_title,
    exam_date_epoch_millis, exam_date_iso, exam_time_formatted,
    exam_date_formatted, room_or_center, reminder_enabled,
    published_by_cr_or_teacher, updated_at, audience,
    source_document_key, source_item_key, source_url, source_hash,
    is_official, extraction_confidence
  )
  select
    x.id, 'global', coalesce(x.subject_id,''), x.subject_name,
    coalesce(x.subject_code,''), x.exam_title, x.exam_date_epoch_millis,
    x.exam_date_iso, coalesce(x.exam_time_formatted,''),
    x.exam_date_formatted, coalesce(x.room_or_center,''), true, true,
    (extract(epoch from now())*1000)::bigint, x.audience,
    x.source_document_key, x.source_item_key, x.source_url, x.source_hash,
    true, x.confidence
  from jsonb_to_recordset(coalesce(p_exams,'[]'::jsonb)) as x(
    id text, subject_id text, subject_name text, subject_code text,
    exam_title text, exam_date_epoch_millis bigint, exam_date_iso text,
    exam_time_formatted text, exam_date_formatted text, room_or_center text,
    audience jsonb, source_document_key text, source_item_key text,
    source_url text, source_hash text, confidence numeric
  )
  where x.id is not null and x.subject_name is not null
    and x.exam_title is not null and x.exam_date_epoch_millis > 0
    and x.confidence >= 0.90 and x.source_item_key is not null
    and x.audience is not null
  on conflict (source_item_key) where source_item_key is not null
  do update set
    subject_name=excluded.subject_name, subject_code=excluded.subject_code,
    exam_title=excluded.exam_title, exam_date_epoch_millis=excluded.exam_date_epoch_millis,
    exam_date_iso=excluded.exam_date_iso, exam_time_formatted=excluded.exam_time_formatted,
    exam_date_formatted=excluded.exam_date_formatted, room_or_center=excluded.room_or_center,
    audience=excluded.audience, source_hash=excluded.source_hash,
    extraction_confidence=excluded.extraction_confidence,
    updated_at=(extract(epoch from now())*1000)::bigint;
  get diagnostics v_exams = row_count;

  insert into public.syllabus_topics (
    id, section_key, subject_id, subject_name, unit_number, topic_title,
    is_completed, updated_at, audience, source_document_key, source_item_key,
    source_url, source_hash, is_official, extraction_confidence
  )
  select
    x.id, 'global', coalesce(x.subject_id,''), x.subject_name,
    x.unit_number, x.topic_title, false,
    (extract(epoch from now())*1000)::bigint, x.audience,
    x.source_document_key, x.source_item_key, x.source_url, x.source_hash,
    true, x.confidence
  from jsonb_to_recordset(coalesce(p_syllabus_topics,'[]'::jsonb)) as x(
    id text, subject_id text, subject_name text, unit_number integer,
    topic_title text, audience jsonb, source_document_key text,
    source_item_key text, source_url text, source_hash text, confidence numeric
  )
  where x.id is not null and x.subject_name is not null
    and x.unit_number between 1 and 20 and x.topic_title is not null
    and x.confidence >= 0.90 and x.source_item_key is not null
    and x.audience is not null
  on conflict (source_item_key) where source_item_key is not null
  do update set
    subject_name=excluded.subject_name, unit_number=excluded.unit_number,
    topic_title=excluded.topic_title, audience=excluded.audience,
    source_hash=excluded.source_hash,
    extraction_confidence=excluded.extraction_confidence,
    updated_at=(extract(epoch from now())*1000)::bigint;
  get diagnostics v_topics = row_count;

  return jsonb_build_object('assignments',v_assignments,'exams',v_exams,'syllabus_topics',v_topics);
end;
$$;
revoke all on function public.campusone_publish_academic_content(text,jsonb,jsonb,jsonb) from public, anon, authenticated;
grant execute on function public.campusone_publish_academic_content(text,jsonb,jsonb,jsonb) to service_role;

-- Only the CampusOne owner can inspect and dismiss uncertain AI proposals.
create or replace function public.campusone_list_academic_review_queue(p_limit integer default 100)
returns setof public.academic_content_review_queue
language plpgsql
security definer
set search_path = public
as $$
begin
  if not public.campusone_is_owner() then
    raise exception 'Owner access required';
  end if;
  return query
    select *
      from public.academic_content_review_queue
     where status = 'PENDING'
     order by created_at desc
     limit greatest(1, least(coalesce(p_limit, 100), 200));
end;
$$;

create or replace function public.campusone_dismiss_academic_review(p_id text)
returns boolean
language plpgsql
security definer
set search_path = public
as $$
begin
  if not public.campusone_is_owner() then
    raise exception 'Owner access required';
  end if;
  update public.academic_content_review_queue
     set status = 'REJECTED',
         updated_at = (extract(epoch from now())*1000)::bigint
   where id = p_id and status = 'PENDING';
  return found;
end;
$$;

revoke all on function public.campusone_list_academic_review_queue(integer) from public, anon, authenticated;
revoke all on function public.campusone_dismiss_academic_review(text) from public, anon, authenticated;
grant execute on function public.campusone_list_academic_review_queue(integer) to authenticated;
grant execute on function public.campusone_dismiss_academic_review(text) to authenticated;
