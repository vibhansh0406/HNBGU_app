create table public.resource_votes (
  resource_id text not null references public.study_resources(id) on delete cascade,
  voter uuid not null default auth.uid(),
  primary key(resource_id,voter)
);
create table public.resource_vote_counts (
  resource_id text primary key references public.study_resources(id) on delete cascade,
  total integer not null default 0
);
alter table public.resource_votes enable row level security;
alter table public.resource_vote_counts enable row level security;
revoke all on public.resource_votes, public.resource_vote_counts from public, anon, authenticated;
grant select, insert on public.resource_votes to authenticated;
grant select on public.resource_vote_counts to authenticated;
create policy own_votes on public.resource_votes for select to authenticated using (voter=(select auth.uid()));
create policy add_vote on public.resource_votes for insert to authenticated with check (
  voter=(select auth.uid()) and exists(
    select 1 from public.study_resources s where s.id=resource_id and not s.is_flagged and not s.is_hidden
  )
);
create policy visible_totals on public.resource_vote_counts for select to authenticated using (
  exists(select 1 from public.study_resources s where s.id=resource_id)
);
create function public.campusone_count_vote() returns trigger language plpgsql
security definer set search_path='' as $$
begin
  insert into public.resource_vote_counts as c(resource_id,total) values(new.resource_id,1)
  on conflict(resource_id) do update set total=c.total+1;
  return new;
end $$;
revoke all on function public.campusone_count_vote() from public,anon,authenticated;
create trigger campusone_count_vote after insert on public.resource_votes
for each row execute function public.campusone_count_vote();

create view public.campusone_resource_feed with (security_invoker=true) as
select s.*,coalesce(c.total,0) as vote_total,(v.voter is not null) as voted_by_me
from public.study_resources s
left join public.resource_vote_counts c on c.resource_id=s.id
left join public.resource_votes v on v.resource_id=s.id and v.voter=(select auth.uid());
revoke all on public.campusone_resource_feed from public,anon,authenticated;
grant select on public.campusone_resource_feed to authenticated;

create function public.campusone_vote_resource(p_id text) returns jsonb language plpgsql
security invoker set search_path='' as $$
declare result jsonb;
begin
  insert into public.resource_votes(resource_id) values(p_id) on conflict do nothing;
  select jsonb_build_object('id',id,'total',vote_total) into result
  from public.campusone_resource_feed where id=p_id and voted_by_me;
  return result;
end $$;
revoke all on function public.campusone_vote_resource(text) from public,anon;
grant execute on function public.campusone_vote_resource(text) to authenticated;
