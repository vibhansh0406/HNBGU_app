create table if not exists public.campusone_push_test_runs (
    user_id uuid not null references public.profiles(id) on delete cascade,
    window_bucket bigint not null,
    started_at bigint not null,
    completed_at bigint,
    device_name text not null default '',
    status text not null default 'RUNNING'
        check (status in ('RUNNING', 'SUCCESS', 'PARTIAL', 'FAILED')),
    accepted_count integer not null default 0 check (accepted_count >= 0),
    failed_count integer not null default 0 check (failed_count >= 0),
    primary key (user_id, window_bucket)
);

alter table public.campusone_push_test_runs enable row level security;
revoke all on table public.campusone_push_test_runs from anon, authenticated, public;
grant select, insert, update, delete on table public.campusone_push_test_runs to service_role;
