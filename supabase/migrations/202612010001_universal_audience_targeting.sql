-- Universal audience targeting foundation.
-- Existing rows retain their legacy section_key and remain visible to the same
-- RLS policies until the client rollout is complete. This migration adds data
-- columns only; it does not widen moderator permissions or weaken RLS.
alter table public.notices
  add column if not exists audience jsonb not null default '{"isEntireUniversity":false,"allCampuses":false,"campuses":[],"allCourses":false,"courseIds":[],"allSemesters":false,"semesters":[],"allSections":false,"sections":[]}'::jsonb;

alter table public.assignments
  add column if not exists audience jsonb not null default '{"isEntireUniversity":false,"allCampuses":false,"campuses":[],"allCourses":false,"courseIds":[],"allSemesters":false,"semesters":[],"allSections":false,"sections":[]}'::jsonb;

alter table public.study_resources
  add column if not exists audience jsonb not null default '{"isEntireUniversity":false,"allCampuses":false,"campuses":[],"allCourses":false,"courseIds":[],"allSemesters":false,"semesters":[],"allSections":false,"sections":[]}'::jsonb;

alter table public.campus_events
  add column if not exists audience jsonb not null default '{"isEntireUniversity":false,"allCampuses":false,"campuses":[],"allCourses":false,"courseIds":[],"allSemesters":false,"semesters":[],"allSections":false,"sections":[]}'::jsonb;

alter table public.timetable_slots
  add column if not exists audience jsonb not null default '{"isEntireUniversity":false,"allCampuses":false,"campuses":[],"allCourses":false,"courseIds":[],"allSemesters":false,"semesters":[],"allSections":false,"sections":[]}'::jsonb;

create index if not exists notices_audience_gin_idx
  on public.notices using gin (audience);
create index if not exists assignments_audience_gin_idx
  on public.assignments using gin (audience);
create index if not exists study_resources_audience_gin_idx
  on public.study_resources using gin (audience);
create index if not exists campus_events_audience_gin_idx
  on public.campus_events using gin (audience);
create index if not exists timetable_slots_audience_gin_idx
  on public.timetable_slots using gin (audience);
