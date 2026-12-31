-- Reviewed session times are separate from legacy section-wide imports. They
-- are visible only through an active enrolment with the exact paper selected.
create table public.academic_timetable_slots (
    id uuid primary key default gen_random_uuid(),
    catalogue_version text not null,
    programme_id text not null,
    cohort_id text not null,
    term_id text not null,
    semester integer not null,
    section text not null check (section in ('A','B','C')),
    offering_id text not null,
    day_of_week integer not null check (day_of_week between 1 and 7),
    starts_at time not null,
    ends_at time not null check (ends_at > starts_at),
    room_number text not null default '' check (length(room_number) <= 100),
    evidence_ref text not null check (length(btrim(evidence_ref)) between 1 and 500),
    unique (catalogue_version, programme_id, cohort_id, term_id, semester, section, offering_id, day_of_week, starts_at),
    foreign key (catalogue_version, programme_id, cohort_id) references public.academic_catalogue_programme_cohorts,
    foreign key (catalogue_version, term_id) references public.academic_catalogue_terms,
    foreign key (catalogue_version, programme_id, semester, offering_id) references public.academic_catalogue_offering_programmes
);

alter table public.academic_timetable_slots enable row level security;
revoke all on public.academic_timetable_slots from public, anon, authenticated;
grant select, insert, update, delete on public.academic_timetable_slots to service_role;

create function public.campusone_my_academic_timetable()
returns table (
    id text, section_key text, subject_id text, subject_name text, subject_code text,
    room_number text, day_of_week integer, start_time text, end_time text, is_elective boolean
)
language sql
stable
security definer
set search_path = ''
as $$
    select slot.id::text,
           'catalogue'::text,
           'enrolled_' || e.term_id || '_' || e.programme_id || '_' || e.cohort_id || '_' || e.semester || '_' || slot.offering_id,
           offering.official_title,
           coalesce(offering.course_code, ''),
           slot.room_number, slot.day_of_week, to_char(slot.starts_at, 'HH24:MI'), to_char(slot.ends_at, 'HH24:MI'), false
    from public.student_academic_enrolments e
    join public.profiles profile on profile.id = e.owner_id and not profile.is_suspended
    join public.student_academic_enrolment_subjects subject on subject.enrolment_id = e.id
    join public.academic_timetable_slots slot on slot.catalogue_version = e.catalogue_version
        and slot.programme_id = e.programme_id and slot.cohort_id = e.cohort_id
        and slot.term_id = e.term_id and slot.semester = e.semester and slot.section = e.section
        and slot.offering_id = subject.offering_id
    join public.academic_catalogue_offerings offering on offering.catalogue_version = slot.catalogue_version
        and offering.offering_id = slot.offering_id and offering.cohort_id = slot.cohort_id
        and offering.verification_status = 'VERIFIED'
    where e.owner_id = (select auth.uid()) and e.archived_at is null
    order by slot.day_of_week, slot.starts_at, slot.id;
$$;

revoke all on function public.campusone_my_academic_timetable() from public, anon;
grant execute on function public.campusone_my_academic_timetable() to authenticated;
