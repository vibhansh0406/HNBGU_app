-- Execute on an isolated seeded database. Both identities are synthetic.
begin;
insert into auth.users (id, email) values
    ('aaaa1111-0000-4000-8000-000000000001', 'academic-a@example.invalid'),
    ('aaaa1111-0000-4000-8000-000000000002', 'academic-b@example.invalid');
insert into public.academic_timetable_slots
    (catalogue_version, programme_id, cohort_id, term_id, semester, section, offering_id, day_of_week, starts_at, ends_at, evidence_ref)
values
    ('1.0.0', 'PROG_UG_BSC_FYUP', 'COHORT_FYUP_2026_ONWARDS', '2026_27_ODD', 1, 'A', 'CRS_FYUP_AMSC_01', 1, '09:00', '10:00', 'synthetic-a'),
    ('1.0.0', 'PROG_UG_BSC_FYUP', 'COHORT_FYUP_2026_ONWARDS', '2026_27_ODD', 1, 'B', 'CRS_FYUP_AMSC_01', 1, '11:00', '12:00', 'synthetic-b'),
    ('1.0.0', 'PROG_UG_BSC_FYUP', 'COHORT_FYUP_2026_ONWARDS', '2026_27_ODD', 1, 'A', 'CRS_FYUP_AMSC_02', 1, '13:00', '14:00', 'synthetic-unselected');
set local role authenticated;
select set_config('request.jwt.claim.sub', 'aaaa1111-0000-4000-8000-000000000001', true);

do $$
declare
    first_id constant uuid := 'aaaa1111-0000-4000-8000-000000000003';
    next_id constant uuid := 'aaaa1111-0000-4000-8000-000000000004';
    answers jsonb := '{
        "catalogue_version":"1.0.0", "programme_id":"PROG_UG_BSC_FYUP",
        "cohort_id":"COHORT_FYUP_2026_ONWARDS", "term_id":"2026_27_ODD",
        "physical_campus_id":"CAMPUS_CHAURAS", "semester":1, "section":"A",
        "admission_group_id":"ADM_BSC_LIFE_SCIENCE", "major_discipline_id":"DISC_BOTANY",
        "minor_discipline_id":"DISC_ZOOLOGY", "md_id_discipline_id":"DISC_GEOLOGY",
        "class_12_subjects":["Physics","Chemistry","Biology"], "class_12_reviewed":true,
        "offering_ids":["CRS_FYUP_AMSC_01"], "confirmed_subjects":["Verified by student"]
    }';
begin
    begin
        perform public.campusone_confirm_academic_enrolment(first_id, null,
            jsonb_set(answers, '{md_id_discipline_id}', '"DISC_CHEMISTRY"'));
        raise exception 'MD/ID restriction did not reject Chemistry';
    exception when raise_exception then
        if sqlerrm <> 'ERR_MDID_STUDIED_IN_10_PLUS_2' then raise; end if;
    end;

    if public.campusone_confirm_academic_enrolment(first_id, null, answers) <> first_id
        or public.campusone_confirm_academic_enrolment(first_id, null, answers) <> first_id then
        raise exception 'Confirmation did not replay idempotently';
    end if;
    if (select count(*) from public.student_academic_enrolment_subjects where enrolment_id = first_id) <> 2 then
        raise exception 'Saved papers or fallback subject are missing';
    end if;
    perform public.campusone_request_academic_subject_correction(first_id, 2, 'Synthetic syllabus evidence');
    begin
        perform public.campusone_review_academic_subject_correction(first_id, 2, 'CRS_FYUP_AMSC_01');
        raise exception 'A student was allowed to approve a fallback paper';
    exception when insufficient_privilege then null;
    end;
    if (select array_agg(start_time) from public.campusone_my_academic_timetable()) is distinct from array['09:00'] then
        raise exception 'Timetable did not isolate selected paper and section';
    end if;
    begin
        perform public.campusone_confirm_academic_enrolment(next_id, null, answers);
        raise exception 'Stale write did not fail';
    exception when raise_exception then
        if sqlerrm <> 'ERR_ENROLMENT_CHANGED' then raise; end if;
    end;
    perform public.campusone_confirm_academic_enrolment(next_id, first_id,
        answers || '{"semester":2,"term_id":"2026_27_EVEN"}');
    if not exists (select 1 from public.student_academic_enrolments where id = first_id and archived_at is not null)
        or (select count(*) from public.student_academic_enrolment_subjects where enrolment_id = first_id) <> 2 then
        raise exception 'Previous enrolment was not retained';
    end if;
end
$$;
select set_config('request.jwt.claim.sub', 'aaaa1111-0000-4000-8000-000000000002', true);
do $$
begin
    if exists (select from public.student_academic_enrolments) or
       exists (select from public.student_academic_enrolment_subjects) or
       exists (select from public.campusone_my_academic_timetable()) or
       exists (select from public.academic_subject_corrections) then
        raise exception 'Cross-account enrolment visibility';
    end if;
    begin
        delete from public.student_academic_enrolments;
        raise exception 'Direct student delete was accepted';
    exception when insufficient_privilege then null;
    end;
end
$$;
rollback;
