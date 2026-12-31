-- Corrections refer to an actual student-confirmed subject. A review records a
-- mapping without editing the pinned catalogue or rewriting past attendance.
create table public.academic_subject_corrections (
    enrolment_id uuid not null,
    position integer not null,
    owner_id uuid not null references auth.users(id) on delete cascade,
    evidence_note text not null check (length(btrim(evidence_note)) between 1 and 500),
    status text not null default 'PENDING' check (status in ('PENDING', 'APPROVED', 'DECLINED')),
    mapped_offering_id text,
    reviewer_id uuid references auth.users(id) on delete set null,
    reviewed_at timestamptz,
    submitted_at timestamptz not null default statement_timestamp(),
    primary key (enrolment_id, position),
    foreign key (enrolment_id, position) references public.student_academic_enrolment_subjects
        on delete cascade,
    check ((status = 'APPROVED') = (mapped_offering_id is not null))
);
create index academic_subject_corrections_owner_idx on public.academic_subject_corrections (owner_id, submitted_at desc);
create index academic_subject_corrections_pending_idx on public.academic_subject_corrections (submitted_at)
    where status = 'PENDING';

alter table public.academic_subject_corrections enable row level security;
revoke all on public.academic_subject_corrections from public, anon, authenticated;
grant select on public.academic_subject_corrections to authenticated;
create policy read_own_or_review_academic_corrections on public.academic_subject_corrections
    for select to authenticated using (
        owner_id = (select auth.uid()) or (select public.campusone_is_owner())
    );

create function public.campusone_request_academic_subject_correction(
    p_enrolment_id uuid, p_position integer, p_evidence_note text
)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
    actor uuid := auth.uid();
begin
    if actor is null or not exists (
        select 1 from public.student_academic_enrolment_subjects s
        join public.profiles p on p.id = s.owner_id and not p.is_suspended
        where s.enrolment_id = p_enrolment_id and s.position = p_position and s.owner_id = actor
            and s.confirmed_label is not null
    ) then raise exception 'ERR_SUBJECT_NOT_AVAILABLE' using errcode = '42501'; end if;

    insert into public.academic_subject_corrections (enrolment_id, position, owner_id, evidence_note)
    values (p_enrolment_id, p_position, actor, btrim(p_evidence_note))
    on conflict (enrolment_id, position) do nothing;
end;
$$;

create function public.campusone_review_academic_subject_correction(
    p_enrolment_id uuid, p_position integer, p_offering_id text
)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
    actor uuid := auth.uid();
    subject public.student_academic_enrolment_subjects;
begin
    if actor is null or public.campusone_is_owner() is not true then
        raise exception 'ERR_CATALOGUE_REVIEW_PERMISSION' using errcode = '42501';
    end if;
    select * into subject from public.student_academic_enrolment_subjects
    where enrolment_id = p_enrolment_id and position = p_position;

    if p_offering_id is not null and not exists (
        select 1 from public.academic_catalogue_offering_programmes p
        join public.academic_catalogue_offerings o using (catalogue_version, offering_id)
        join public.student_academic_enrolments e on e.id = p_enrolment_id and e.cohort_id = o.cohort_id
        where p.catalogue_version = subject.catalogue_version and p.programme_id = subject.programme_id
            and p.semester = subject.semester and p.offering_id = p_offering_id
            and o.verification_status = 'VERIFIED'
    ) then raise exception 'ERR_PAPER_NOT_IN_CURRICULUM'; end if;
    update public.academic_subject_corrections
    set status = case when p_offering_id is null then 'DECLINED' else 'APPROVED' end,
        mapped_offering_id = p_offering_id, reviewer_id = actor, reviewed_at = statement_timestamp()
    where enrolment_id = p_enrolment_id and position = p_position and status = 'PENDING';
    if not found then raise exception 'ERR_CORRECTION_NOT_PENDING'; end if;
end;
$$;

revoke all on function public.campusone_request_academic_subject_correction(uuid, integer, text),
    public.campusone_review_academic_subject_correction(uuid, integer, text) from public, anon;
grant execute on function public.campusone_request_academic_subject_correction(uuid, integer, text),
    public.campusone_review_academic_subject_correction(uuid, integer, text) to authenticated;
