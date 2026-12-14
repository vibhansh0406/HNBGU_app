-- CampusOne official-source ingestion metadata.
-- The monitor runs outside the Android client and uses a Supabase service-role
-- secret held by GitHub Actions. Never ship that secret in the APK.

alter table public.notices
  add column if not exists source_origin text not null default 'MANUAL',
  add column if not exists source_key text,
  add column if not exists source_url text not null default '',
  add column if not exists source_page_url text not null default '',
  add column if not exists source_last_updated text not null default '',
  add column if not exists source_hash text not null default '',
  add column if not exists notify_students boolean not null default true;

create unique index if not exists notices_source_key_unique
  on public.notices (source_key)
  where source_key is not null;

create index if not exists notices_source_origin_created_idx
  on public.notices (source_origin, created_at desc);

-- Existing manual notices continue notifying by default. Automated official
-- source items can be indexed in the feed without flooding every student.
drop trigger if exists notices_notify on public.notices;
create trigger notices_notify
  after insert on public.notices
  for each row
  when (new.notify_students is true)
  execute function public.campusone_notice_notify();

comment on column public.notices.source_origin is
  'MANUAL or HNBGU_AUTO; identifies the publishing pipeline.';
comment on column public.notices.source_key is
  'Stable SHA-256 identity for an official source document; unique when present.';
comment on column public.notices.notify_students is
  'Controls creation of inbox notifications by the notices_notify trigger.';
