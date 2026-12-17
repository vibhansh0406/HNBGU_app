-- CampusOne: remote app config + in-app update announcements.
--
-- 1. platform_settings gets the "latest release" columns and a free-form
--    remote_config jsonb, so many tweaks (banner text, flags, links) can be
--    changed from the dashboard WITHOUT shipping a new APK.
-- 2. campusone_app_config(): the ONLY thing the app reads at launch. Public
--    (anon + authenticated, so a force-update/maintenance screen works even
--    before sign-in) and returns a fixed allow-list of fields. It deliberately
--    leaves out updated_by (an admin e-mail address).
-- 3. campusone_announce_release(): called by CI after a GitHub release, or by
--    you from the SQL editor. NOT executable by app users.
--
-- Everything is idempotent (the migrate workflow re-runs every file).

alter table public.platform_settings
  add column if not exists latest_version_code integer not null default 0,
  add column if not exists latest_version_name text not null default '',
  add column if not exists min_supported_version_code integer not null default 0,
  add column if not exists update_url text not null default '',
  add column if not exists update_notes text not null default '',
  add column if not exists remote_config jsonb not null default '{}'::jsonb;

create or replace function public.campusone_app_config()
returns jsonb
language sql
stable
security definer
set search_path = pg_catalog, public
as $function$
  select jsonb_build_object(
    'maintenance_mode', s.maintenance_mode,
    'maintenance_message', left(s.maintenance_message, 2000),
    'announcement_enabled', s.announcement_enabled,
    'announcement_banner', left(s.announcement_banner, 500),
    'registration_enabled', s.registration_enabled,
    'resource_uploads_enabled', s.resource_uploads_enabled,
    'feature_notices', s.feature_notices,
    'feature_resources', s.feature_resources,
    'feature_assignments', s.feature_assignments,
    'feature_events', s.feature_events,
    'feature_attendance', s.feature_attendance,
    'latest_version_code', s.latest_version_code,
    'latest_version_name', left(s.latest_version_name, 32),
    'min_supported_version_code', s.min_supported_version_code,
    'update_url', left(s.update_url, 512),
    'update_notes', left(s.update_notes, 600),
    'remote_config', s.remote_config
  )
  from public.platform_settings s
  where s.id = 'global';
$function$;

revoke all on function public.campusone_app_config() from public;
grant execute on function public.campusone_app_config() to anon, authenticated;

create or replace function public.campusone_announce_release(
  p_version_code integer,
  p_version_name text,
  p_update_url text,
  p_notes text default '',
  p_min_supported integer default null,
  p_allow_downgrade boolean default false
)
returns jsonb
language plpgsql
security definer
set search_path = pg_catalog, public
as $function$
declare
  v_current integer;
begin
  if p_version_code is null or p_version_code <= 0 then
    raise exception 'invalid version code';
  end if;
  if coalesce(p_update_url, '') !~ '^https://github\.com/[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+/releases/' then
    raise exception 'update url must be a GitHub releases URL';
  end if;

  select latest_version_code into v_current
    from public.platform_settings where id = 'global' for update;
  if not found then
    raise exception 'platform_settings row "global" is missing';
  end if;

  if p_version_code < v_current and not coalesce(p_allow_downgrade, false) then
    raise exception 'version code % is older than the announced latest %', p_version_code, v_current;
  end if;
  if p_min_supported is not null and (p_min_supported < 0 or p_min_supported > p_version_code) then
    raise exception 'min supported version must be between 0 and the announced version code';
  end if;

  update public.platform_settings
     set latest_version_code = p_version_code,
         latest_version_name = left(coalesce(p_version_name, ''), 32),
         update_url = p_update_url,
         update_notes = left(coalesce(p_notes, ''), 600),
         min_supported_version_code = coalesce(p_min_supported, min_supported_version_code),
         updated_at = (extract(epoch from now()) * 1000)::bigint
   where id = 'global';

  return jsonb_build_object(
    'ok', true,
    'latest_version_code', p_version_code,
    'min_supported_version_code',
      (select min_supported_version_code from public.platform_settings where id = 'global')
  );
end;
$function$;

-- Not callable by app users, only by the database owner (CI via SUPABASE_DB_URL
-- or the SQL editor).
revoke all on function public.campusone_announce_release(integer, text, text, text, integer, boolean)
  from public, anon, authenticated;
