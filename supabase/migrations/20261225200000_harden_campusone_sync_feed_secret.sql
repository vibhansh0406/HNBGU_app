-- Harden public.campusone_sync_feed.
--
-- The previous definition embedded the shared secret as plaintext inside the
-- function body, where anyone able to read pg_proc/pg_get_functiondef could
-- recover it. This migration:
--   1. generates a new 256-bit secret into Supabase Vault (only the project
--      owner can read it, via Dashboard > Project Settings > Vault),
--   2. rewrites the function to compare the caller-supplied p_secret against
--      the Vault value instead of a literal in the source,
--   3. restricts EXECUTE to anon (the Google Apps Script caller authenticates
--      with the anon apikey plus p_secret) and service_role, revoking PUBLIC
--      and authenticated (no app caller uses this RPC).
--
-- POTENTIAL DOWNTIME: the Apps Script caller must be updated with the new
-- Vault secret (Project Settings > Script properties) or its every-5-minute
-- sync will start failing with "unauthorized" until it is.

do $do$
begin
  if not exists (
    select 1 from vault.secrets where name = 'campusone_sync_feed_secret'
  ) then
    perform vault.create_secret(
      replace(gen_random_uuid()::text, '-', '')
        || replace(gen_random_uuid()::text, '-', ''),
      'campusone_sync_feed_secret',
      'CampusOne sync feed shared secret for the Google Apps Script caller'
    );
  end if;
end
$do$;

create or replace function public.campusone_sync_feed(p_secret text, p_since timestamp with time zone)
returns jsonb
language plpgsql
security definer
set search_path = pg_catalog, public
as $function$
declare
  expected text;
  ea jsonb;
  ar jsonb;
begin
  select ds.decrypted_secret into expected
  from vault.decrypted_secrets ds
  where ds.name = 'campusone_sync_feed_secret'
  limit 1;

  if expected is null or p_secret is null or p_secret <> expected then
    raise exception 'unauthorized';
  end if;

  select coalesce(jsonb_agg(to_jsonb(t) order by t.created_at), '[]'::jsonb) into ea
  from (
    select id, created_at, name, course, year, interest, problems, contributions, availability, note, contact
    from public.public_early_access_submissions
    where created_at > coalesce(p_since, 'epoch'::timestamptz)
  ) t;

  select coalesce(jsonb_agg(to_jsonb(t) order by t.created_at), '[]'::jsonb) into ar
  from (
    select id, created_at, name, email, app_version, device_model, overall_rating, sections_tested, bugs, suggestions, what_worked, use_after_launch
    from public.public_app_reviews
    where created_at > coalesce(p_since, 'epoch'::timestamptz)
  ) t;

  return jsonb_build_object('early_access', ea, 'app_reviews', ar);
end;
$function$;

revoke all on function public.campusone_sync_feed(text, timestamp with time zone) from public;
revoke execute on function public.campusone_sync_feed(text, timestamp with time zone) from authenticated;
grant execute on function public.campusone_sync_feed(text, timestamp with time zone) to anon, service_role;
