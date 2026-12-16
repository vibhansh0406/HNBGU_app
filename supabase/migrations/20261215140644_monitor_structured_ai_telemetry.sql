alter table public.hnbgu_monitor_run_items
  add column if not exists structured_ai_status text not null default 'NOT_INVOKED',
  add column if not exists structured_ai_provider text not null default '',
  add column if not exists structured_ai_model text not null default '',
  add column if not exists structured_ai_attempts jsonb not null default '[]'::jsonb,
  add column if not exists structured_ai_response text not null default '',
  add column if not exists structured_content_counts jsonb not null default '{}'::jsonb,
  add column if not exists structured_publish_counts jsonb not null default '{}'::jsonb;
