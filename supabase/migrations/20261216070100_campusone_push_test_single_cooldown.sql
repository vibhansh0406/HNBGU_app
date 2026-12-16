alter table public.campusone_push_test_runs
    drop constraint if exists campusone_push_test_runs_pkey;

alter table public.campusone_push_test_runs
    add constraint campusone_push_test_runs_pkey primary key (user_id);
