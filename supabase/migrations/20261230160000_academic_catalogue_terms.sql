-- Research calendar dates remain prospectus dates. Eligibility and progression
-- must be confirmed separately, including for cohorts with delayed exams.
create table public.academic_catalogue_sessions (
    catalogue_version text references public.academic_catalogue_releases,
    session_id text,
    session_label text not null,
    session_commencement_date date not null,
    primary key (catalogue_version, session_id)
);
create table public.academic_catalogue_terms (
    catalogue_version text,
    session_id text not null,
    term_id text,
    parity text not null check (parity in ('ODD', 'EVEN')),
    prospectus_start_date date not null,
    prospectus_end_date date not null check (prospectus_end_date >= prospectus_start_date),
    evidence_ids text[] not null,
    primary key (catalogue_version, term_id),
    unique (catalogue_version, session_id, parity),
    foreign key (catalogue_version, session_id) references public.academic_catalogue_sessions
);

alter table public.academic_catalogue_sessions enable row level security;
alter table public.academic_catalogue_terms enable row level security;
revoke all privileges on public.academic_catalogue_sessions, public.academic_catalogue_terms
    from public, anon, authenticated;
grant select on public.academic_catalogue_sessions, public.academic_catalogue_terms to authenticated;
create policy catalogue_read on public.academic_catalogue_sessions for select to authenticated
    using ((select auth.uid()) is not null);
create policy catalogue_read on public.academic_catalogue_terms for select to authenticated
    using ((select auth.uid()) is not null);
