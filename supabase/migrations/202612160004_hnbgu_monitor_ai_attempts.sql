-- Preserve the ordered model fallback attempts for each AI-assisted document.
alter table public.hnbgu_monitor_run_items
  add column if not exists ai_attempts jsonb not null default '[]'::jsonb;

comment on column public.hnbgu_monitor_run_items.ai_attempts is
  'Provider/model attempts and statuses from the optional AI calendar extraction fallback.';
notify pgrst, 'reload schema';
