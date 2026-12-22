-- CampusOne public website forms (Cloudflare Pages Functions write here with
-- the service-role key; RLS is enabled with no policies so anon/authenticated
-- roles get zero access). Applied to production 2026-12-22.

create table if not exists public.public_early_access_submissions (
  id uuid primary key default gen_random_uuid(),
  name text not null,
  course text not null default '',
  year text not null default '',
  interest text not null default '',
  problems jsonb not null default '[]'::jsonb,
  contributions jsonb not null default '[]'::jsonb,
  availability text not null default '',
  note text not null default '',
  contact text not null,
  created_at timestamptz not null default now()
);
create unique index if not exists idx_public_early_access_contact
  on public.public_early_access_submissions(contact);
alter table public.public_early_access_submissions enable row level security;

create table if not exists public.public_app_reviews (
  id uuid primary key default gen_random_uuid(),
  name text not null,
  email text not null,
  app_version text not null default '',
  device_model text not null default '',
  overall_rating smallint not null check (overall_rating between 1 and 5),
  sections_tested jsonb not null default '[]'::jsonb,
  bugs text not null default '',
  suggestions text not null default '',
  what_worked text not null default '',
  use_after_launch text not null default '',
  created_at timestamptz not null default now()
);
create unique index if not exists idx_public_app_reviews_email_lower
  on public.public_app_reviews(lower(email));
alter table public.public_app_reviews enable row level security;
