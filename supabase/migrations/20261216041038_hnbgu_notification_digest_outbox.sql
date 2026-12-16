-- Reliable, deduplicated push queue for the HNBGU monitor.
-- The GitHub scheduled monitor retries pending rows on every run.
create table if not exists public.hnbgu_notification_outbox (
  id text primary key,
  payload jsonb not null,
  status text not null default 'PENDING'
    check (status in ('PENDING', 'SENT', 'FAILED')),
  attempts integer not null default 0,
  last_error text not null default '',
  created_at bigint not null default (extract(epoch from now()) * 1000)::bigint,
  updated_at bigint not null default (extract(epoch from now()) * 1000)::bigint,
  sent_at bigint
);

create index if not exists hnbgu_notification_outbox_pending_idx
  on public.hnbgu_notification_outbox (status, created_at)
  where status = 'PENDING';

alter table public.hnbgu_notification_outbox enable row level security;
revoke all on table public.hnbgu_notification_outbox from anon, authenticated;
grant all on table public.hnbgu_notification_outbox to service_role;

comment on table public.hnbgu_notification_outbox is
  'Server-only idempotent queue for grouped HNBGU urgent alerts and smart digests.';
