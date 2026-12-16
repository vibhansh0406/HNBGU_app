-- Revised HNBGU date sheets identify the previous date alongside the new one.
-- Replace only the matching, same-audience exam row from an earlier source document.
-- The RPC remains service-role-only and runs its delete/insert in one transaction.
create or replace function public.campusone_replace_academic_document_events(
  p_source_document_key text,
  p_events jsonb
)
returns integer
language plpgsql
security invoker
set search_path = public
as $campusone$
declare
  v_inserted integer := 0;
begin
  if p_source_document_key is null or btrim(p_source_document_key) = ''
     or jsonb_typeof(p_events) <> 'array' then
    raise exception 'A document key and JSON event array are required';
  end if;

  -- Remove an older exam only when the revised PDF explicitly supplies its old date
  -- and the date, title, programme audience, course code and semester all match.
  delete from public.academic_calendar_events a
  using jsonb_to_recordset(p_events) as e(
    title text,
    event_type text,
    event_date date,
    supersedes_date date,
    audience jsonb,
    course_code text,
    semester integer
  )
  where e.supersedes_date is not null
    and e.event_type = 'EXAM'
    and a.event_type = 'EXAM'
    and a.source_document_key <> p_source_document_key
    and a.event_date = e.supersedes_date
    and a.title = e.title
    and a.audience = coalesce(e.audience, '{"isEntireUniversity":true}'::jsonb)
    and a.course_code = coalesce(e.course_code, '')
    and a.semester is not distinct from e.semester;

  -- Replace the complete event set for this source. This also removes withdrawn rows.
  delete from public.academic_calendar_events
   where source_document_key = p_source_document_key;

  insert into public.academic_calendar_events (
    source_key, source_document_key, title, description, event_date, event_type,
    audience, course_code, course_name, semester, source_url, source_page_url,
    source_hash, confidence, is_official
  )
  select
    e.source_key, p_source_document_key, e.title, coalesce(e.description, ''),
    e.event_date, e.event_type, coalesce(e.audience, '{"isEntireUniversity":true}'::jsonb),
    coalesce(e.course_code, ''), coalesce(e.course_name, ''), e.semester,
    e.source_url, coalesce(e.source_page_url, ''), coalesce(e.source_hash, ''),
    coalesce(e.confidence, 0.8), coalesce(e.is_official, true)
  from jsonb_to_recordset(p_events) as e(
    source_key text,
    title text,
    description text,
    event_date date,
    event_type text,
    audience jsonb,
    course_code text,
    course_name text,
    semester integer,
    source_url text,
    source_page_url text,
    source_hash text,
    confidence numeric,
    is_official boolean
  );

  get diagnostics v_inserted = row_count;
  return v_inserted;
end;
$campusone$;

revoke all on function public.campusone_replace_academic_document_events(text, jsonb) from public, anon, authenticated;
grant execute on function public.campusone_replace_academic_document_events(text, jsonb) to service_role;

notify pgrst, 'reload schema';
