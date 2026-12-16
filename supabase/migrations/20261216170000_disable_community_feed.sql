-- CampusOne: disable the discontinued Community feed without deleting historical data.
-- RLS remains enabled and no authenticated policies are left on these tables.
-- The service_role keeps its existing privileges for recovery/export purposes.

do $community_disable$
declare
    v_policy record;
begin
    for v_policy in
        select schemaname, tablename, policyname
          from pg_policies
         where schemaname = 'public'
           and tablename in (
               'community_posts',
               'community_comments',
               'community_likes'
           )
    loop
        execute format(
            'drop policy if exists %I on %I.%I',
            v_policy.policyname,
            v_policy.schemaname,
            v_policy.tablename
        );
    end loop;
end
$community_disable$;

alter table public.community_posts enable row level security;
alter table public.community_comments enable row level security;
alter table public.community_likes enable row level security;

-- This SECURITY DEFINER RPC would otherwise allow authenticated users to
-- moderate community content even after the direct table policies are removed.
revoke all on function public.admin_moderate_community(text, text, text)
    from public, anon, authenticated;
grant execute on function public.admin_moderate_community(text, text, text)
    to service_role;

comment on table public.community_posts is
    'Community feed disabled in CampusOne on 2026-12-16. Historical rows retained; authenticated RLS access intentionally revoked.';
comment on table public.community_comments is
    'Community feed disabled in CampusOne on 2026-12-16. Historical rows retained; authenticated RLS access intentionally revoked.';
comment on table public.community_likes is
    'Community feed disabled in CampusOne on 2026-12-16. Historical rows retained; authenticated RLS access intentionally revoked.';
