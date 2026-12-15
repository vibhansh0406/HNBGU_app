-- HNBGU academic intelligence: course-scoped exam dates, holidays and academic milestones.
create table if not exists public.academic_calendar_events (
  id uuid primary key default gen_random_uuid(),
  source_key text not null unique,
  source_document_key text not null,
  title text not null,
  description text not null default '',
  event_date date not null,
  event_type text not null check (event_type in ('EXAM','HOLIDAY','ACADEMIC_ACTIVITY','DEADLINE')),
  audience jsonb not null default '{"isEntireUniversity":true}'::jsonb,
  course_code text not null default '',
  course_name text not null default '',
  semester integer,
  source_url text not null,
  source_page_url text not null default '',
  source_hash text not null default '',
  confidence numeric not null default 0.8 check (confidence between 0 and 1),
  is_official boolean not null default true,
  created_at bigint not null default (extract(epoch from now()) * 1000)::bigint,
  updated_at bigint not null default (extract(epoch from now()) * 1000)::bigint
);
create index if not exists academic_calendar_events_date_idx
  on public.academic_calendar_events (event_date asc, event_type);
create index if not exists academic_calendar_events_audience_idx
  on public.academic_calendar_events using gin (audience);
create index if not exists academic_calendar_events_document_idx
  on public.academic_calendar_events (source_document_key);

alter table public.academic_calendar_events enable row level security;
drop policy if exists academic_calendar_events_read_scoped on public.academic_calendar_events;
create policy academic_calendar_events_read_scoped on public.academic_calendar_events
  for select to authenticated
  using (
    public.campusone_is_owner()
    or public.campusone_has_permission('MANAGE_TIMETABLE')
    or exists (
      select 1 from public.profiles p
       where p.id = auth.uid()
         and (
           coalesce((academic_calendar_events.audience ->> 'isEntireUniversity')::boolean, false)
           or (
             (coalesce((academic_calendar_events.audience ->> 'allCampuses')::boolean, false)
               or coalesce(academic_calendar_events.audience -> 'campuses', '[]'::jsonb) ? p.college_name)
             and (coalesce((academic_calendar_events.audience ->> 'allCourses')::boolean, false)
               or coalesce(academic_calendar_events.audience -> 'courseIds', '[]'::jsonb) ? p.course_id)
             and (coalesce((academic_calendar_events.audience ->> 'allSemesters')::boolean, false)
               or coalesce(academic_calendar_events.audience -> 'semesters', '[]'::jsonb) @> jsonb_build_array(p.semester))
             and (coalesce((academic_calendar_events.audience ->> 'allSections')::boolean, false)
               or coalesce(academic_calendar_events.audience -> 'sections', '[]'::jsonb) ? upper(coalesce(p.section, '')))
           )
         )
    )
  );
revoke all on table public.academic_calendar_events from anon, authenticated;
grant select on table public.academic_calendar_events to authenticated;
grant all on table public.academic_calendar_events to service_role;

-- Private scan index avoids downloading and reparsing every unchanged PDF every 20 minutes.
create table if not exists public.academic_document_scans (
  source_key text primary key,
  source_hash text not null default '',
  source_url text not null default '',
  event_count integer not null default 0,
  status text not null check (status in ('PARSED','NO_MATCH')),
  scanned_at bigint not null default (extract(epoch from now()) * 1000)::bigint
);
alter table public.academic_document_scans enable row level security;
revoke all on table public.academic_document_scans from anon, authenticated;
grant all on table public.academic_document_scans to service_role;



-- Replace a document's entire event set atomically. Revised/withdrawn date sheets
-- cannot leave stale exam dates in the app calendar.
create or replace function public.campusone_replace_academic_document_events(
  p_source_document_key text,
  p_events jsonb
)
returns integer
language plpgsql
security definer
set search_path = public
as $campusone$
declare
  v_inserted integer := 0;
begin
  if auth.role() <> 'service_role' then
    raise exception 'service_role is required';
  end if;
  if p_source_document_key is null or btrim(p_source_document_key) = ''
     or jsonb_typeof(p_events) <> 'array' then
    raise exception 'A document key and JSON event array are required';
  end if;

  delete from public.academic_calendar_events
   where source_document_key = p_source_document_key;

  insert into public.academic_calendar_events (
    source_key, source_document_key, title, description, event_date, event_type,
    audience, course_code, course_name, semester, source_url, source_page_url,
    source_hash, confidence, is_official
  )
  select
    e.source_key, p_source_document_key, e.title, coalesce(e.description, ''),
    e.event_date, e.event_type, coalesce(e.audience, '{"isEntireUniversity":true}'::jsonb),
    coalesce(e.course_code, ''), coalesce(e.course_name, ''), e.semester,
    e.source_url, coalesce(e.source_page_url, ''), coalesce(e.source_hash, ''),
    coalesce(e.confidence, 0.8), coalesce(e.is_official, true)
  from jsonb_to_recordset(p_events) as e(
    source_key text,
    title text,
    description text,
    event_date date,
    event_type text,
    audience jsonb,
    course_code text,
    course_name text,
    semester integer,
    source_url text,
    source_page_url text,
    source_hash text,
    confidence numeric,
    is_official boolean
  );

  get diagnostics v_inserted = row_count;
  return v_inserted;
end;
$campusone$;

revoke all on function public.campusone_replace_academic_document_events(text, jsonb) from public, anon, authenticated;
grant execute on function public.campusone_replace_academic_document_events(text, jsonb) to service_role;


notify pgrst, 'reload schema';
