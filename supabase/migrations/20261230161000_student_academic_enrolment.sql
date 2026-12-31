-- An account confirms its own academic record. Legacy profile scope and attendance
-- remain intact, and enrolment never grants access to section content.
create table public.student_academic_enrolments (
    id uuid primary key,
    owner_id uuid not null references auth.users(id) on delete cascade,
    catalogue_version text not null,
    programme_id text not null,
    cohort_id text not null,
    term_id text not null,
    physical_campus_id text not null,
    semester integer not null check (semester > 0),
    section text not null check (section in ('A', 'B', 'C')),
    admission_group_id text,
    major_discipline_id text,
    minor_discipline_id text,
    md_id_discipline_id text,
    class_12_subjects text[] not null default '{}',
    bcom_minor_track text check (bcom_minor_track in ('ECONOMICS', 'ACCOUNTING_AND_FINANCE')),
    confirmed_at timestamptz not null default statement_timestamp(),
    archived_at timestamptz,
    request jsonb not null,
    foreign key (catalogue_version, programme_id, cohort_id)
        references public.academic_catalogue_programme_cohorts,
    foreign key (catalogue_version, term_id) references public.academic_catalogue_terms,
    foreign key (catalogue_version, physical_campus_id) references public.academic_catalogue_campuses,
    foreign key (catalogue_version, admission_group_id, programme_id)
        references public.academic_catalogue_admission_programmes,
    foreign key (catalogue_version, major_discipline_id) references public.academic_catalogue_disciplines,
    foreign key (catalogue_version, minor_discipline_id) references public.academic_catalogue_disciplines,
    foreign key (catalogue_version, md_id_discipline_id) references public.academic_catalogue_disciplines,
    unique (id, owner_id, catalogue_version, programme_id, semester)
);

create unique index student_academic_enrolment_current_idx
    on public.student_academic_enrolments (owner_id) where archived_at is null;
create index student_academic_enrolment_history_idx
    on public.student_academic_enrolments (owner_id, confirmed_at desc);

create table public.student_academic_enrolment_subjects (
    enrolment_id uuid not null,
    owner_id uuid not null,
    catalogue_version text not null,
    programme_id text not null,
    semester integer not null,
    position integer not null check (position between 1 and 40),
    offering_id text,
    confirmed_label text check (length(btrim(confirmed_label)) between 1 and 100),
    primary key (enrolment_id, position),
    check (num_nonnulls(offering_id, confirmed_label) = 1),
    foreign key (enrolment_id, owner_id, catalogue_version, programme_id, semester)
        references public.student_academic_enrolments (id, owner_id, catalogue_version, programme_id, semester)
        on delete cascade,
    foreign key (catalogue_version, programme_id, semester, offering_id)
        references public.academic_catalogue_offering_programmes
);

create index student_academic_enrolment_subjects_owner_idx
    on public.student_academic_enrolment_subjects (owner_id, enrolment_id);

alter table public.student_academic_enrolments enable row level security;
alter table public.student_academic_enrolment_subjects enable row level security;
revoke all privileges on public.student_academic_enrolments, public.student_academic_enrolment_subjects
    from public, anon, authenticated;
grant select on public.student_academic_enrolments, public.student_academic_enrolment_subjects to authenticated;
create policy read_own_academic_enrolment on public.student_academic_enrolments
    for select to authenticated using (owner_id = (select auth.uid()));
create policy read_own_academic_enrolment_subjects on public.student_academic_enrolment_subjects
    for select to authenticated using (owner_id = (select auth.uid()));

create function public.campusone_confirm_academic_enrolment(
    p_requested_id uuid,
    p_previous_id uuid,
    p_answers jsonb
)
returns uuid
language plpgsql
security definer
set search_path = ''
as $$
declare
    actor uuid := auth.uid();
    current_enrolment public.student_academic_enrolments;
    existing_enrolment public.student_academic_enrolments;
    programme public.academic_catalogue_programmes;
    version text := p_answers->>'catalogue_version';
    programme_key text := p_answers->>'programme_id';
    cohort_key text := p_answers->>'cohort_id';
    term_key text := p_answers->>'term_id';
    campus_key text := p_answers->>'physical_campus_id';
    admission_key text := nullif(p_answers->>'admission_group_id', '');
    major_key text := nullif(p_answers->>'major_discipline_id', '');
    minor_key text := nullif(p_answers->>'minor_discipline_id', '');
    md_key text := nullif(p_answers->>'md_id_discipline_id', '');
    bcom_track text := nullif(p_answers->>'bcom_minor_track', '');
    selected_semester integer := (p_answers->>'semester')::integer;
    selected_section text := p_answers->>'section';
    school_subjects text[];
    selected_papers text[];
    manual_subjects text[];
begin
    if actor is null or p_requested_id is null then
        raise exception 'ERR_AUTHENTICATION_REQUIRED' using errcode = '42501';
    end if;

    -- Serialize confirmations by the same student and reject suspended or absent profiles.
    perform 1 from public.profiles where id = actor and not is_suspended for update;
    if not found then raise exception 'ERR_PROFILE_UNAVAILABLE' using errcode = '42501'; end if;

    select * into existing_enrolment from public.student_academic_enrolments
    where id = p_requested_id and owner_id = actor;
    if found then
        if existing_enrolment.request is distinct from p_answers then
            raise exception 'ERR_RETRY_PAYLOAD_CHANGED';
        end if;
        return p_requested_id;
    end if;

    select * into current_enrolment from public.student_academic_enrolments
    where owner_id = actor and archived_at is null;
    if current_enrolment.id is distinct from p_previous_id then
        raise exception 'ERR_ENROLMENT_CHANGED';
    end if;

    select * into programme from public.academic_catalogue_programmes
    where catalogue_version = version and programme_id = programme_key;
    if not found or selected_semester is null or selected_semester not between 1 and programme.total_semesters
        or not exists (
            select 1 from public.academic_catalogue_programme_cohorts
            where catalogue_version = version and programme_id = programme_key and cohort_id = cohort_key
        ) then
        raise exception 'ERR_PROGRAMME_TERM_UNAVAILABLE';
    end if;
    if not exists (
        select 1 from public.academic_catalogue_terms where catalogue_version = version and term_id = term_key
    ) then raise exception 'ERR_PROGRAMME_TERM_UNAVAILABLE'; end if;

    if not exists (
        select 1 from public.academic_catalogue_campuses
        where catalogue_version = version and campus_id = campus_key and is_physical_campus
    ) or programme.teaching_campus_id not in (campus_key, 'CAMPUS_SHARED_BIRLA_CHAURAS', 'CAMPUS_SRINAGAR_UNSPECIFIED') then
        raise exception 'ERR_PROGRAMME_NOT_OFFERED_AT_BIRLA_CHAURAS';
    end if;

    if length(p_answers::text) > 15000 then raise exception 'ERR_ACADEMIC_SELECTION_TOO_LONG'; end if;
    school_subjects := array(select btrim(value) from jsonb_array_elements_text(coalesce(p_answers->'class_12_subjects', '[]')));
    selected_papers := array(select value from jsonb_array_elements_text(coalesce(p_answers->'offering_ids', '[]')));
    manual_subjects := array(select btrim(value) from jsonb_array_elements_text(coalesce(p_answers->'confirmed_subjects', '[]')));
    if cardinality(school_subjects) > 16 or cardinality(selected_papers) + cardinality(manual_subjects) > 40
        or exists (select 1 from unnest(school_subjects || manual_subjects) as labels(label)
                   where label is null or length(label) not between 1 and 100)
        or (select count(distinct lower(label)) from unnest(manual_subjects) as labels(label)) <> cardinality(manual_subjects)
        or (select count(distinct paper_id) from unnest(selected_papers) as papers(paper_id)) <> cardinality(selected_papers)
    then raise exception 'ERR_INVALID_ACADEMIC_SELECTION'; end if;

    if programme.curriculum_model = 'MODEL_A_FYUP_FLEXIBLE' then
        if p_answers->'class_12_reviewed' is distinct from 'true'::jsonb then
            raise exception 'ERR_CLASS_12_NOT_CONFIRMED';
        end if;
        if (select count(distinct discipline) from unnest(array[major_key, minor_key, md_key]) as d(discipline)) <> 3
        then raise exception 'ERR_DUPLICATE_DISCIPLINE'; end if;
        if not exists (
            select 1 from public.academic_catalogue_admission_programmes
            where catalogue_version = version and admission_group_id = admission_key and programme_id = programme_key
        ) then raise exception 'ERR_INVALID_ADMISSION_GROUP'; end if;
        if not exists (
            select 1
            from public.academic_catalogue_discipline_memberships major
            join public.academic_catalogue_discipline_groups major_group using (catalogue_version, group_id)
            join public.academic_catalogue_discipline_groups minor_group
                on minor_group.catalogue_version = major.catalogue_version
                and minor_group.major_minor_cluster = major_group.major_minor_cluster
            join public.academic_catalogue_discipline_memberships minor
                on minor.catalogue_version = minor_group.catalogue_version and minor.group_id = minor_group.group_id
            join public.academic_catalogue_admission_disciplines admitted_major
                on admitted_major.catalogue_version = major.catalogue_version and admitted_major.group_id = major.group_id
                and admitted_major.choice = 'MAJOR' and admitted_major.admission_group_id = admission_key
            join public.academic_catalogue_admission_disciplines admitted_minor
                on admitted_minor.catalogue_version = minor.catalogue_version and admitted_minor.group_id = minor.group_id
                and admitted_minor.choice = 'MINOR' and admitted_minor.admission_group_id = admission_key
            where major.catalogue_version = version and major.discipline_id = major_key and minor.discipline_id = minor_key
        ) then raise exception 'ERR_CROSS_CLUSTER_MAJOR_MINOR'; end if;
        if not exists (select 1 from public.academic_catalogue_disciplines
                       where catalogue_version = version and discipline_id = md_key)
        then raise exception 'ERR_UNKNOWN_DISCIPLINE'; end if;
        if exists (
            select 1 from public.academic_catalogue_disciplines as discipline
            cross join unnest(discipline.ten_plus_two_conflict_subjects) as conflicts(subject)
            join unnest(school_subjects) as studied(subject) on lower(conflicts.subject) = lower(studied.subject)
            where discipline.catalogue_version = version and discipline.discipline_id = md_key
        ) then raise exception 'ERR_MDID_STUDIED_IN_10_PLUS_2'; end if;
        if current_enrolment.programme_id = programme_key and selected_semester between 3 and 6
            and (current_enrolment.major_discipline_id is distinct from major_key
                 or current_enrolment.minor_discipline_id is distinct from minor_key)
        then raise exception 'ERR_LOCKED_DISCIPLINE_CHANGE'; end if;
    elsif num_nonnulls(admission_key, major_key, minor_key, md_key) > 0 or cardinality(school_subjects) > 0 then
        raise exception 'ERR_UNEXPECTED_SUBJECT_PICKER';
    end if;

    if programme_key = 'PROG_UG_BCOM_FYUP' and selected_semester >= 3 then
        if bcom_track is null or bcom_track not in ('ECONOMICS', 'ACCOUNTING_AND_FINANCE') then
            raise exception 'ERR_BCOM_MINOR_REQUIRED';
        end if;
        if current_enrolment.programme_id = programme_key and current_enrolment.semester >= 3
            and current_enrolment.bcom_minor_track is distinct from bcom_track then
            raise exception 'ERR_LOCKED_DISCIPLINE_CHANGE';
        end if;
    elsif bcom_track is not null then raise exception 'ERR_INVALID_ACADEMIC_SELECTION';
    end if;

    if exists (
        select 1 from unnest(selected_papers) as selected(paper_id)
        where not exists (
            select 1 from public.academic_catalogue_offering_programmes as paper
            join public.academic_catalogue_offerings as offering using (catalogue_version, offering_id)
            where paper.catalogue_version = version and paper.programme_id = programme_key
                and paper.semester = selected_semester and paper.offering_id = selected.paper_id
                and offering.cohort_id = cohort_key and offering.verification_status = 'VERIFIED'
        )
    ) then raise exception 'ERR_PAPER_NOT_IN_CURRICULUM'; end if;

    update public.student_academic_enrolments set archived_at = statement_timestamp()
    where id = current_enrolment.id and owner_id = actor;
    insert into public.student_academic_enrolments (
        id, owner_id, catalogue_version, programme_id, cohort_id, term_id, physical_campus_id, semester, section,
        admission_group_id, major_discipline_id, minor_discipline_id, md_id_discipline_id, class_12_subjects,
        bcom_minor_track, request
    ) values (
        p_requested_id, actor, version, programme_key, cohort_key, term_key, campus_key, selected_semester,
        selected_section, admission_key, major_key, minor_key, md_key, school_subjects, bcom_track, p_answers
    );
    insert into public.student_academic_enrolment_subjects (
        enrolment_id, owner_id, catalogue_version, programme_id, semester, position, offering_id, confirmed_label
    )
    select p_requested_id, actor, version, programme_key, selected_semester, ordinal, paper_id, null
    from unnest(selected_papers) with ordinality as papers(paper_id, ordinal)
    union all
    select p_requested_id, actor, version, programme_key, selected_semester,
           cardinality(selected_papers) + ordinal, null, label
    from unnest(manual_subjects) with ordinality as labels(label, ordinal);
    return p_requested_id;
end;
$$;

revoke all on function public.campusone_confirm_academic_enrolment(uuid, uuid, jsonb) from public, anon;
grant execute on function public.campusone_confirm_academic_enrolment(uuid, uuid, jsonb) to authenticated;
