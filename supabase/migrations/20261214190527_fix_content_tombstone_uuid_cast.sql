-- Generic tombstone cleanup compares the text target_id with model IDs.
-- Notices use UUID IDs, so cast NEW.id to text to avoid failing every insert/update.
create or replace function public.campusone_clear_content_tombstone()
returns trigger
language plpgsql
security definer
set search_path to 'public'
as $function$
begin
  if tg_argv[0] = 'SUBJECT' then
    if not coalesce(new.is_enrolled, false) then
      return new;
    end if;
  end if;

  delete from public.campusone_content_tombstones
   where target_type = tg_argv[0]
     and target_id = new.id::text;

  return new;
end;
$function$;
