-- Test the scheduler with a synthetic, explicitly reviewed window.
begin;
insert into auth.users (id, email) values ('bbbb1111-0000-4000-8000-000000000001', 'progression@example.invalid');
insert into public.academic_progression_windows
    (catalogue_version, programme_id, cohort_id, source_term_id, target_term_id, opens_on, closes_on, evidence_ref)
values ('1.0.0', 'PROG_UG_BPHARM', 'COHORT_REGULATORY_STANDARD', '2026_27_ODD', '2026_27_EVEN',
        (statement_timestamp() at time zone 'Asia/Kolkata')::date,
        (statement_timestamp() at time zone 'Asia/Kolkata')::date + 2, 'synthetic reviewed window');
set local role authenticated;
select set_config('request.jwt.claim.sub', 'bbbb1111-0000-4000-8000-000000000001', true);
select public.campusone_confirm_academic_enrolment('bbbb1111-0000-4000-8000-000000000002', null, '{
  "catalogue_version":"1.0.0", "programme_id":"PROG_UG_BPHARM", "cohort_id":"COHORT_REGULATORY_STANDARD",
  "term_id":"2026_27_ODD", "physical_campus_id":"CAMPUS_CHAURAS", "semester":1, "section":"A"
}');
do $$
begin
    begin
        perform public.campusone_queue_progression_prompts(1);
        raise exception 'A student was allowed to run the queue';
    exception when insufficient_privilege then null;
    end;
end
$$;
reset role;
set local role service_role;
do $$
begin
    if public.campusone_queue_progression_prompts(1) <> 1 or public.campusone_queue_progression_prompts(1) <> 0 then
        raise exception 'A duplicated or missing progression prompt was produced';
    end if;
end
$$;
reset role;
set local role authenticated;
do $$
begin
    if (select target_semester from public.student_academic_progression_prompts) is distinct from 2
       or (select semester from public.student_academic_enrolments where archived_at is null) is distinct from 1 then
        raise exception 'Prompt must leave the current enrollment and term unchanged';
    end if;
end
$$;
rollback;
