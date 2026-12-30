-- Immutable catalogue snapshots. New releases add rows; student data stays in the
-- existing profile, timetable and attendance tables.
create table public.academic_catalogue_releases (
    catalogue_version text primary key,
    academic_session text not null,
    generated_on date not null,
    catalogue_sha256 text not null check (catalogue_sha256 ~ '^[0-9a-f]{64}$'),
    terms_sha256 text not null check (terms_sha256 ~ '^[0-9a-f]{64}$')
);
create table public.academic_catalogue_campuses (
    catalogue_version text references public.academic_catalogue_releases,
    campus_id text,
    official_name text not null,
    is_physical_campus boolean not null,
    primary key (catalogue_version, campus_id),
    check (is_physical_campus = (campus_id in ('CAMPUS_BIRLA', 'CAMPUS_CHAURAS')))
);
create table public.academic_catalogue_schools (
    catalogue_version text references public.academic_catalogue_releases,
    school_id text,
    official_name text not null,
    primary key (catalogue_version, school_id)
);
create table public.academic_catalogue_departments (
    catalogue_version text,
    department_id text,
    official_name text not null,
    school_id text not null,
    teaching_campus_id text not null,
    campus_verification_status text not null,
    primary key (catalogue_version, department_id),
    foreign key (catalogue_version, school_id) references public.academic_catalogue_schools,
    foreign key (catalogue_version, teaching_campus_id) references public.academic_catalogue_campuses
);
create table public.academic_catalogue_cohorts (
    catalogue_version text references public.academic_catalogue_releases,
    cohort_id text,
    label text not null,
    scheme text not null,
    primary key (catalogue_version, cohort_id)
);
create table public.academic_catalogue_programmes (
    catalogue_version text,
    programme_id text,
    official_name text not null,
    anchor_department_id text not null,
    teaching_campus_id text not null,
    curriculum_model text not null,
    total_semesters integer not null check (total_semesters > 0),
    verification_status text not null,
    primary key (catalogue_version, programme_id),
    foreign key (catalogue_version, anchor_department_id) references public.academic_catalogue_departments,
    foreign key (catalogue_version, teaching_campus_id) references public.academic_catalogue_campuses
);
create index academic_catalogue_programmes_campus_idx
    on public.academic_catalogue_programmes (catalogue_version, teaching_campus_id, official_name);
create table public.academic_catalogue_programme_cohorts (
    catalogue_version text,
    programme_id text,
    cohort_id text,
    primary key (catalogue_version, programme_id, cohort_id),
    foreign key (catalogue_version, programme_id) references public.academic_catalogue_programmes,
    foreign key (catalogue_version, cohort_id) references public.academic_catalogue_cohorts
);
create table public.academic_catalogue_discipline_groups (
    catalogue_version text references public.academic_catalogue_releases,
    group_id text,
    name text not null,
    major_minor_cluster text not null,
    primary key (catalogue_version, group_id)
);
create table public.academic_catalogue_disciplines (
    catalogue_version text,
    discipline_id text,
    official_name text not null,
    department_id text not null,
    teaching_campus_id text not null,
    ten_plus_two_conflict_subjects text[] not null,
    primary key (catalogue_version, discipline_id),
    foreign key (catalogue_version, department_id) references public.academic_catalogue_departments,
    foreign key (catalogue_version, teaching_campus_id) references public.academic_catalogue_campuses
);
create table public.academic_catalogue_discipline_memberships (
    catalogue_version text,
    discipline_id text,
    group_id text,
    primary key (catalogue_version, discipline_id, group_id),
    foreign key (catalogue_version, discipline_id) references public.academic_catalogue_disciplines,
    foreign key (catalogue_version, group_id) references public.academic_catalogue_discipline_groups
);
create table public.academic_catalogue_admission_groups (
    catalogue_version text references public.academic_catalogue_releases,
    admission_group_id text,
    official_name text not null,
    primary key (catalogue_version, admission_group_id)
);
create table public.academic_catalogue_admission_programmes (
    catalogue_version text,
    admission_group_id text,
    programme_id text,
    primary key (catalogue_version, admission_group_id, programme_id),
    foreign key (catalogue_version, admission_group_id) references public.academic_catalogue_admission_groups,
    foreign key (catalogue_version, programme_id) references public.academic_catalogue_programmes
);
create index academic_catalogue_admission_programme_idx
    on public.academic_catalogue_admission_programmes (catalogue_version, programme_id);
create table public.academic_catalogue_admission_disciplines (
    catalogue_version text,
    admission_group_id text,
    group_id text,
    choice text check (choice in ('MAJOR', 'MINOR')),
    primary key (catalogue_version, admission_group_id, choice, group_id),
    foreign key (catalogue_version, admission_group_id) references public.academic_catalogue_admission_groups,
    foreign key (catalogue_version, group_id) references public.academic_catalogue_discipline_groups
);
create table public.academic_catalogue_offerings (
    catalogue_version text,
    offering_id text,
    course_code text,
    official_title text not null,
    category text not null,
    credits integer not null check (credits > 0),
    theory_credits integer not null check (theory_credits >= 0),
    practical_credits integer not null check (practical_credits >= 0),
    offering_department_id text not null,
    teaching_campus_id text not null,
    cohort_id text not null,
    verification_status text not null,
    primary key (catalogue_version, offering_id),
    foreign key (catalogue_version, offering_department_id) references public.academic_catalogue_departments,
    foreign key (catalogue_version, teaching_campus_id) references public.academic_catalogue_campuses,
    foreign key (catalogue_version, cohort_id) references public.academic_catalogue_cohorts
);
create table public.academic_catalogue_offering_programmes (
    catalogue_version text,
    offering_id text,
    programme_id text,
    semester integer check (semester > 0),
    primary key (catalogue_version, programme_id, semester, offering_id),
    foreign key (catalogue_version, offering_id) references public.academic_catalogue_offerings,
    foreign key (catalogue_version, programme_id) references public.academic_catalogue_programmes
);

do $catalogue$
declare
    catalogue_table text;
begin
    foreach catalogue_table in array array[
        'releases', 'campuses', 'schools', 'departments', 'cohorts', 'programmes',
        'programme_cohorts', 'discipline_groups', 'disciplines', 'discipline_memberships',
        'admission_groups', 'admission_programmes', 'admission_disciplines', 'offerings',
        'offering_programmes'
    ]
    loop
        catalogue_table := 'academic_catalogue_' || catalogue_table;
        execute format('alter table public.%I enable row level security', catalogue_table);
        execute format('revoke all privileges on public.%I from public, anon, authenticated', catalogue_table);
        execute format('grant select on public.%I to authenticated', catalogue_table);
        execute format(
            'create policy catalogue_read on public.%I for select to authenticated using ((select auth.uid()) is not null)',
            catalogue_table
        );
    end loop;
end
$catalogue$;
