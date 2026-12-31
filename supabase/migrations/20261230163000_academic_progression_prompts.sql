-- Only an explicitly reviewed window can open a confirmation prompt. The
-- catalogue's published dates and device attendance never approve progression.
create table public.academic_progression_windows (
    catalogue_version text not null,
    programme_id text not null,
    cohort_id text not null,
    source_term_id text not null,
    target_term_id text not null,
    opens_on date not null,
    closes_on date not null check (closes_on >= opens_on),
    evidence_ref text not null check (length(btrim(evidence_ref)) between 1 and 500),
    primary key (catalogue_version, programme_id, cohort_id, source_term_id),
    check (source_term_id <> target_term_id),
    foreign key (catalogue_version, programme_id, cohort_id) references public.academic_catalogue_programme_cohorts,
    foreign key (catalogue_version, source_term_id) references public.academic_catalogue_terms,
    foreign key (catalogue_version, target_term_id) references public.academic_catalogue_terms
);
create index academic_progression_window_dates_idx on public.academic_progression_windows (opens_on, closes_on);

create table public.student_academic_progression_prompts (
    source_enrolment_id uuid not null,
    owner_id uuid not null,
    catalogue_version text not null,
    programme_id text not null,
    source_semester integer not null,
    target_term_id text not null,
    target_semester integer not null check (target_semester = source_semester + 1),
    created_at timestamptz not null default statement_timestamp(),
    primary key (source_enrolment_id, target_term_id),
    foreign key (source_enrolment_id, owner_id, catalogue_version, programme_id, source_semester)
        references public.student_academic_enrolments (id, owner_id, catalogue_version, programme_id, semester)
        on delete cascade,
    foreign key (catalogue_version, target_term_id) references public.academic_catalogue_terms
);
create index student_progression_prompts_owner_idx on public.student_academic_progression_prompts (owner_id, source_enrolment_id);

create index student_academic_enrolment_progression_idx on public.student_academic_enrolments (
    catalogue_version, programme_id, cohort_id, term_id, id
) where archived_at is null;

alter table public.academic_progression_windows enable row level security;
alter table public.student_academic_progression_prompts enable row level security;
revoke all on public.academic_progression_windows, public.student_academic_progression_prompts from public, anon, authenticated;
grant select, insert, update, delete on public.academic_progression_windows to service_role;
grant select on public.student_academic_progression_prompts to authenticated;
create policy read_own_current_progression_prompt on public.student_academic_progression_prompts
    for select to authenticated using (
        owner_id = (select auth.uid()) and exists (
            select 1 from public.student_academic_enrolments e
            where e.id = source_enrolment_id and e.owner_id = (select auth.uid()) and e.archived_at is null
        )
    );

create function public.campusone_queue_progression_prompts(p_limit integer default 125)
returns integer
language plpgsql
security definer
set search_path = ''
as $$
declare
    queued integer;
    campus_day date := (statement_timestamp() at time zone 'Asia/Kolkata')::date;
begin
    if p_limit is null or p_limit not between 1 and 250 then raise exception 'ERR_INVALID_BATCH_SIZE'; end if;
    -- The transaction releases the lock on success, timeout or worker failure.
    if not pg_try_advisory_xact_lock(5211, 141) then return 0; end if;
    with ready as (
        select enrolment.id, enrolment.owner_id, enrolment.catalogue_version,
               enrolment.programme_id, enrolment.semester, schedule.target_term_id
        from public.academic_progression_windows schedule
        join public.student_academic_enrolments enrolment
            on enrolment.catalogue_version = schedule.catalogue_version and enrolment.programme_id = schedule.programme_id
            and enrolment.cohort_id = schedule.cohort_id and enrolment.term_id = schedule.source_term_id
        join public.academic_catalogue_programmes programme
            on programme.catalogue_version = enrolment.catalogue_version and programme.programme_id = enrolment.programme_id
        join public.profiles profile on profile.id = enrolment.owner_id and not profile.is_suspended
        where schedule.opens_on <= campus_day and schedule.closes_on >= campus_day and enrolment.archived_at is null
            and enrolment.semester < programme.total_semesters
            and not exists (
                select 1 from public.student_academic_progression_prompts prompt
                where prompt.source_enrolment_id = enrolment.id and prompt.target_term_id = schedule.target_term_id
            )
        order by enrolment.id
        limit p_limit
        for update of enrolment skip locked
    )
    insert into public.student_academic_progression_prompts
        (source_enrolment_id, owner_id, catalogue_version, programme_id, source_semester, target_term_id, target_semester)
    select id, owner_id, catalogue_version, programme_id, semester, target_term_id, semester + 1 from ready
    on conflict do nothing;
    get diagnostics queued = row_count;
    return queued;
end;
$$;

revoke all on function public.campusone_queue_progression_prompts(integer) from public, anon, authenticated;
grant execute on function public.campusone_queue_progression_prompts(integer) to service_role;
