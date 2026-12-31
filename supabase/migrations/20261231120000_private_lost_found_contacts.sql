-- Preserve legacy post payloads while keeping contact details off the shared board.
create table public.lost_found_private_contacts (
  item_id text primary key references public.lost_found_items(id) on delete cascade deferrable initially deferred,
  owner_uid text not null,
  contact text not null
);
alter table public.lost_found_private_contacts enable row level security;
revoke all on public.lost_found_private_contacts from anon, authenticated, public;

lock table public.lost_found_items in share row exclusive mode;
insert into public.lost_found_private_contacts(item_id,owner_uid,contact)
select id,poster_uid,coalesce(nullif(trim(poster_phone),''),trim(poster_email))
from public.lost_found_items where trim(poster_phone) <> '' or trim(poster_email) <> '';
update public.lost_found_items set poster_phone='',poster_email=''
where poster_phone <> '' or poster_email <> '';

create function public.campusone_store_item_contact() returns trigger
language plpgsql security definer set search_path = '' as $$
declare contact_value text := coalesce(nullif(trim(new.poster_phone),''),trim(new.poster_email));
begin
  if tg_op='UPDATE' and (new.id,new.poster_uid) is distinct from (old.id,old.poster_uid) then
    raise exception 'Item identity is immutable';
  end if;
  if contact_value <> '' and (auth.uid() is null or auth.uid()::text = new.poster_uid) then
    insert into public.lost_found_private_contacts as c(item_id,owner_uid,contact)
    values(new.id,new.poster_uid,contact_value)
    on conflict(item_id) do update set contact=excluded.contact where c.owner_uid=excluded.owner_uid;
  end if;
  new.poster_phone := '';
  new.poster_email := '';
  return new;
end $$;
revoke all on function public.campusone_store_item_contact() from public,anon,authenticated;
create trigger campusone_store_item_contact before insert or update on public.lost_found_items
for each row execute function public.campusone_store_item_contact();

create function public.campusone_check_claim() returns trigger
language plpgsql security definer set search_path = '' as $$
declare owner_id text;
begin
  select poster_uid into owner_id from public.lost_found_items
  where id=new.item_id and not is_hidden and not is_resolved for share;
  if owner_id is null or owner_id <> new.poster_uid or new.requester_uid=owner_id then
    raise exception 'Invalid or closed item';
  end if;
  new.revealed_contact_info := null;
  if tg_op='INSERT' then
    if new.requester_uid is distinct from auth.uid()::text or new.status is distinct from 'PENDING' then
      raise exception 'Invalid claim';
    end if;
  else
    if auth.uid()::text is distinct from owner_id or old.status is distinct from 'PENDING'
      or new.status is null or new.status not in ('ACCEPTED','IGNORED')
      or (to_jsonb(new)-'status'-'revealed_contact_info') is distinct from
         (to_jsonb(old)-'status'-'revealed_contact_info') then
      raise exception 'Only the poster may decide a pending claim';
    end if;
    if new.status='ACCEPTED' then
      select contact into new.revealed_contact_info from public.lost_found_private_contacts
      where item_id=new.item_id and owner_uid=owner_id;
      if new.revealed_contact_info is null then raise exception 'No contact supplied'; end if;
    end if;
  end if;
  return new;
end $$;
revoke all on function public.campusone_check_claim() from public,anon,authenticated;
drop trigger if exists lost_found_contact_requests_guard on public.lost_found_contact_requests;
create trigger campusone_check_claim before insert or update on public.lost_found_contact_requests
for each row execute function public.campusone_check_claim();

