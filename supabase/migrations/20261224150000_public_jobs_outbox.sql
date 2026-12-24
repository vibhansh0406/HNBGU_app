-- Async outbox queue for website side-effects (free-tier alternative to
-- Cloudflare Queues). Service-role only: RLS on with no public policies.
create table if not exists public.public_jobs (
  id bigint generated always as identity primary key,
  kind text not null,
  payload jsonb not null default '{}'::jsonb,
  status text not null default 'queued' check (status in ('queued', 'running', 'done', 'failed')),
  attempts int not null default 0,
  last_error text,
  run_after timestamptz not null default now(),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create index if not exists public_jobs_due_idx on public.public_jobs (status, run_after);

alter table public.public_jobs enable row level security;
-- Intentionally no policies: only the service-role key (which bypasses RLS) may
-- read or write. The website Functions use SUPABASE_SERVICE_ROLE_KEY.
