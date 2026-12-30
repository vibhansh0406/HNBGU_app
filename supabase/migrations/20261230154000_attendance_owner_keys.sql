-- The legacy table uses id alone as its primary key. New clients send
-- "<owner>:<local id>". Keep existing owned legacy keys stable on retries.
create or replace function public.campusone_resolve_attendance_id()
returns trigger language plpgsql security invoker set search_path = '' as $$
declare
  prefix text := new.user_id || ':';
  local_id text := substr(new.id, length(prefix)+1);
begin
  if starts_with(new.id, prefix) then
    if not starts_with(local_id, new.subject_id || '_' || new.date_iso || '_')
      or new.date_iso > (statement_timestamp() at time zone 'Asia/Kolkata')::date::text
      or new.date_iso <> (to_timestamp(new.updated_at / 1000.0) at time zone 'Asia/Kolkata')::date::text
    then raise exception 'Invalid attendance key or edit day'; end if;
    if exists (select from public.attendance_logs where user_id=new.user_id and id=local_id) then
      new.id := local_id;
    end if;
  end if;
  return new;
end $$;
revoke all on function public.campusone_resolve_attendance_id() from public, anon, authenticated;
create or replace trigger campusone_attendance_owner_key before insert on public.attendance_logs
for each row execute function public.campusone_resolve_attendance_id();

-- The optional binary mirror must see the same slot as pre-upgrade clients.
do $migration$
begin
  if to_regprocedure('public.campusone_attendance_slot_key(text,text,text)') is not null then
    execute $ddl$
      create or replace function public.campusone_attendance_slot_key(p_id text,p_subject_id text,p_date_iso text)
      returns text language sql immutable set search_path = '' as $body$
        with keys as (
          select regexp_replace(p_id, '^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}:', '') as id,
                 p_subject_id || '_' || p_date_iso || '_' as raw_prefix,
                 p_subject_id || '_' || public.campusone_attendance_canonical_date(p_date_iso) || '_' as normalized
        )
        select coalesce(nullif(trim(case
          when starts_with(id, raw_prefix) then substr(id,length(raw_prefix)+1)
          when starts_with(id, normalized) then substr(id,length(normalized)+1)
          else id end), ''), 'default') from keys
      $body$
    $ddl$;
  end if;
end $migration$;
