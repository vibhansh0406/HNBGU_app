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

notify pgrst, 'reload schema';
