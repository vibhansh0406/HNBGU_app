-- Isolated CI only, all fixtures rolled back.
begin;
insert into auth.users(id, email) values
  ('c1000000-0000-4000-8000-000000000091', 'queue-moderator-ci@example.invalid'),
  ('c1000000-0000-4000-8000-000000000092', 'queue-student-ci@example.invalid');
insert into public.profiles(id, email) values
  ('c1000000-0000-4000-8000-000000000091', 'queue-moderator-ci@example.invalid'),
  ('c1000000-0000-4000-8000-000000000092', 'queue-student-ci@example.invalid')
on conflict(id) do nothing;
-- Only for rollback-only fixture creation in isolated bootstrap DB.
alter table public.profiles disable trigger a_campusone_guard_profile_metadata;
alter table public.profiles disable trigger campusone_enforce_role;
update public.profiles set role = 'MODERATOR', is_moderator_approved = true, college_id = 'hnbgu'
where id = 'c1000000-0000-4000-8000-000000000091';
alter table public.profiles enable trigger campusone_enforce_role;
alter table public.profiles enable trigger a_campusone_guard_profile_metadata;
insert into public.academic_content_review_queue(id, source_document_key, proposed_category, created_at, assigned_to, task_status)
select 'ci-queue-' || lpad(i::text, 3, '0'), 'ci-document-' || i, 'EXAM',
  1000 + i / 5,
  case when i <= 45 then 'c1000000-0000-4000-8000-000000000091'::uuid else null end,
  case when i <= 40 then 'ASSIGNED' when i <= 45 then 'SUBMITTED' else 'UNASSIGNED' end
from generate_series(1,129) as i;

-- Owner identity is a synthetic JWT claim in this isolated test database.
set local role authenticated;
select set_config('request.jwt.claim.sub', 'b2b52ade-0fcc-4e1d-9c39-ca284789c960', true);
select set_config('request.jwt.claims', '{"sub":"b2b52ade-0fcc-4e1d-9c39-ca284789c960","role":"authenticated"}', true);
do $$
declare
  p jsonb;
  r jsonb;
  cursor_time bigint;
  cursor_id text;
  seen text[] := '{}';
begin
  loop
    p := public.campusone_academic_review_page(false,24,cursor_time,cursor_id);
    if (p->>'total')::int <> 129 or (p->>'unassigned')::int <> 84
       or (p->>'in_progress')::int <> 40 or (p->>'submitted')::int <> 5 then
      raise exception 'Owner aggregate counts incorrect';
    end if;
    if jsonb_array_length(p->'rows') > 24 then raise exception 'Page not bounded'; end if;
    for r in select * from jsonb_array_elements(p->'rows') loop
      if (r->>'id') = any(seen) then raise exception 'Duplicate cursor row'; end if;
      seen := array_append(seen,r->>'id');
      cursor_time := (r->>'created_at')::bigint;
      cursor_id := r->>'id';
    end loop;
    exit when not (p->>'has_more')::boolean;
  end loop;
  if cardinality(seen) <> 129 then raise exception 'Missing queue rows'; end if;
end $$;
select set_config('request.jwt.claim.sub','c1000000-0000-4000-8000-000000000091',true);
select set_config('request.jwt.claims','{"sub":"c1000000-0000-4000-8000-000000000091","role":"authenticated"}',true);
do $$
declare p jsonb; last_row jsonb;
begin
  p := public.campusone_academic_review_page(true,40);
  if (p->>'total')::int <> 45 or jsonb_array_length(p->'rows') <> 40 or not (p->>'has_more')::boolean then
    raise exception 'Moderator first page incorrect';
  end if;
  last_row := p->'rows'->39;
  p := public.campusone_academic_review_page(true,40,(last_row->>'created_at')::bigint,last_row->>'id');
  if jsonb_array_length(p->'rows') <> 5 or (p->>'has_more')::boolean then raise exception 'Moderator last page incorrect'; end if;
  begin
    perform public.campusone_academic_review_page(false);
    raise exception 'Moderator gained owner query';
  exception when insufficient_privilege then null;
  end;
end $$;
select set_config('request.jwt.claim.sub','c1000000-0000-4000-8000-000000000092',true);
select set_config('request.jwt.claims','{"sub":"c1000000-0000-4000-8000-000000000092","role":"authenticated"}',true);
do $$
begin
  begin
    perform public.campusone_academic_review_page(true);
    raise exception 'Student gained moderator query';
  exception when insufficient_privilege then null;
  end;
  begin
    perform public.campusone_academic_review_page(false);
    raise exception 'Student gained owner query';
  exception when insufficient_privilege then null;
  end;
end $$;
reset role;
do $$ begin
  if has_function_privilege('anon','public.campusone_academic_review_page(boolean,integer,bigint,text)','EXECUTE') then raise exception 'Anonymous execution grant'; end if;
  if (select prosecdef from pg_proc where oid = 'public.campusone_academic_review_page(boolean,integer,bigint,text)'::regprocedure) then raise exception 'RLS bypass'; end if;
end $$;
rollback;
