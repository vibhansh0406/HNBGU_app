alter table public.subjects add column if not exists credits integer not null default 4;
create index if not exists campusone_subjects_section_idx on public.subjects(section_key);
