-- Durable execution telemetry for the HNBGU scheduled monitor.
-- Only the trusted service_role can write. Only the verified platform owner can read.

create table if not exists public.hnbgu_monitor_runs (
  id uuid primary key,
  status text not null check (status in ('RUNNING','SUCCESS','PARTIAL','FAILED')),
  trigger_type text not null default 'unknown',
  workflow_run_id text not null default '',
  workflow_run_number integer not null default 0,
  workflow_name text not null default '',
  workflow_url text not null default '',
  commit_sha text not null default '',
  started_at bigint not null,
  finished_at bigint,
  heartbeat_at bigint not null,
  sources_total integer not null default 0,
  pages_ok integer not null default 0,
  pages_failed integer not null default 0,
  records_discovered integer not null default 0,
  notices_new integer not null default 0,
  notices_updated integer not null default 0,
  notices_unchanged integer not null default 0,
  pdfs_downloaded integer not null default 0,
  pdfs_failed integer not null default 0,
  academic_scans integer not null default 0,
  academic_events integer not null default 0,
  notifications_queued integer not null default 0,
  notifications_sent integer not null default 0,
  notifications_failed integer not null default 0,
  errors_count integer not null default 0,
  ai_providers_configured jsonb not null default '[]'::jsonb,
  ai_models_used jsonb not null default '[]'::jsonb,
  summary text not null default '',
  last_error text not null default ''
);
create index if not exists hnbgu_monitor_runs_started_idx
  on public.hnbgu_monitor_runs (started_at desc);

create table if not exists public.hnbgu_monitor_run_events (
  id uuid primary key default gen_random_uuid(),
  run_id uuid not null references public.hnbgu_monitor_runs(id) on delete cascade,
  level text not null default 'INFO',
  stage text not null default 'monitor',
  message text not null,
  details jsonb not null default '{}'::jsonb,
  created_at bigint not null
);
create index if not exists hnbgu_monitor_run_events_run_idx
  on public.hnbgu_monitor_run_events (run_id, created_at desc);

create table if not exists public.hnbgu_monitor_run_items (
  id uuid primary key default gen_random_uuid(),
  run_id uuid not null references public.hnbgu_monitor_runs(id) on delete cascade,
  source_key text not null default '',
  title text not null default '',
  source_page_url text not null default '',
  source_url text not null default '',
  document_url text not null default '',
  published_at_text text not null default '',
  decision text not null default 'SKIPPED'
    check (decision in ('NEW','UPDATED','UNCHANGED','SKIPPED','ERROR')),
  category text not null default '',
  importance text not null default '',
  notify_students boolean not null default false,
  audience jsonb not null default '{}'::jsonb,
  audience_scope text not null default '',
  routing_reason text not null default '',
  importance_reason text not null default '',
  notify_reason text not null default '',
  source_hash text not null default '',
  pdf_bytes bigint not null default 0,
  pdf_text_preview text not null default '',
  ai_status text not null default '',
  ai_provider text not null default '',
  ai_model text not null default '',
  ai_response text not null default '',
  extracted_events jsonb not null default '[]'::jsonb,
  result_reason text not null default '',
  error text not null default '',
  created_at bigint not null
);
create index if not exists hnbgu_monitor_run_items_run_idx
  on public.hnbgu_monitor_run_items (run_id, created_at desc);
create index if not exists hnbgu_monitor_run_items_decision_idx
  on public.hnbgu_monitor_run_items (run_id, decision);

alter table public.hnbgu_monitor_runs enable row level security;
alter table public.hnbgu_monitor_run_events enable row level security;
alter table public.hnbgu_monitor_run_items enable row level security;

revoke all on public.hnbgu_monitor_runs from anon, authenticated;
revoke all on public.hnbgu_monitor_run_events from anon, authenticated;
revoke all on public.hnbgu_monitor_run_items from anon, authenticated;
grant select on public.hnbgu_monitor_runs to authenticated;
grant select on public.hnbgu_monitor_run_events to authenticated;
grant select on public.hnbgu_monitor_run_items to authenticated;
grant all on public.hnbgu_monitor_runs to service_role;
grant all on public.hnbgu_monitor_run_events to service_role;
grant all on public.hnbgu_monitor_run_items to service_role;

drop policy if exists hnbgu_monitor_runs_owner_read on public.hnbgu_monitor_runs;
create policy hnbgu_monitor_runs_owner_read on public.hnbgu_monitor_runs
  for select to authenticated
  using ((select public.campusone_is_owner()));

drop policy if exists hnbgu_monitor_events_owner_read on public.hnbgu_monitor_run_events;
create policy hnbgu_monitor_events_owner_read on public.hnbgu_monitor_run_events
  for select to authenticated
  using ((select public.campusone_is_owner()));

drop policy if exists hnbgu_monitor_items_owner_read on public.hnbgu_monitor_run_items;
create policy hnbgu_monitor_items_owner_read on public.hnbgu_monitor_run_items
  for select to authenticated
  using ((select public.campusone_is_owner()));

comment on table public.hnbgu_monitor_runs is
  'Execution history and health metrics for the GitHub Actions HNBGU monitor.';
comment on table public.hnbgu_monitor_run_events is
  'Timestamped, append-only phase and error log for an HNBGU monitor run.';
comment on table public.hnbgu_monitor_run_items is
  'Per-source document decisions, parsing results, audience routing and optional AI calendar extraction trace.';

notify pgrst, 'reload schema';
