-- Directory repair must distinguish missing registrations from intentional
-- profile removals. Keep Auth and audit history intact. Only explicit profile
-- bootstrap may register this identity again. No student rows are backfilled here.
create index if not exists campusone_removed_profile_audit_idx
  on public.audit_logs (target_id)
  where action = 'admin_delete_user' and target_type = 'profile' and result = 'SUCCESS';

create or replace function public.admin_delete_user(p_uid uuid)
returns jsonb
language plpgsql
security definer
set search_path = pg_catalog, public, pg_temp
as $$
declare
  v_target public.profiles;
begin
  if auth.uid() is null or public.campusone_has_permission('MANAGE_USERS') is not true then
    perform public.campusone_audit('admin_delete_user', 'profile', p_uid::text,
      '{}'::jsonb, 'DENIED');
    return jsonb_build_object('ok', false, 'error', 'Missing MANAGE_USERS permission');
  end if;

  if p_uid = auth.uid() then
    return jsonb_build_object('ok', false, 'error', 'Cannot remove your own profile');
  end if;
  select * into v_target from public.profiles where id = p_uid for update;
  if v_target.id is null then
    return jsonb_build_object('ok', false, 'error', 'User not found');
  end if;
  if v_target.id = 'b2b52ade-0fcc-4e1d-9c39-ca284789c960'::uuid then
    return jsonb_build_object('ok', false, 'error', 'Owner account is protected');
  end if;

  delete from public.profiles where id = p_uid;
  if not found or exists (select from public.profiles where id = p_uid) then
    return jsonb_build_object('ok', false, 'error', 'Profile removal not confirmed');
  end if;
  perform public.campusone_audit('admin_delete_user', 'profile', p_uid::text,
    jsonb_build_object('role', v_target.role));

  return jsonb_build_object('ok', true);
end;
$$;

create or replace function public.campusone_admin_sync_profiles()
returns jsonb
language plpgsql
security definer
set search_path = pg_catalog, public, pg_temp
as $$
declare
  v_uid uuid := auth.uid();
  v_inserted integer := 0;
begin
  if v_uid is null then
    return jsonb_build_object('ok', false, 'error', 'Not signed in');
  end if;
  if public.campusone_has_permission('VIEW_USERS') is not true then
    return jsonb_build_object('ok', false, 'error', 'Missing VIEW_USERS permission');
  end if;

  insert into public.profiles (id, email, full_name, created_at, updated_at)
  select
    u.id,
    lower(coalesce(u.email, '')),
    coalesce(
      nullif(u.raw_user_meta_data ->> 'full_name', ''),
      nullif(u.raw_user_meta_data ->> 'name', ''),
      ''
    ),
    (extract(epoch from now()) * 1000)::bigint,
    (extract(epoch from now()) * 1000)::bigint
  from auth.users u
  where not exists (select from public.profiles p where p.id = u.id)
    and not exists (
      select from public.audit_logs a
      where a.action = 'admin_delete_user' and a.target_type = 'profile'
        and a.result = 'SUCCESS' and a.target_id = u.id::text
    )
  on conflict (id) do nothing;

  get diagnostics v_inserted = row_count;

  perform public.campusone_audit(
    'SYNC_REGISTERED_PROFILES',
    'profiles',
    null,
    jsonb_build_object('inserted', v_inserted)
  );

  return jsonb_build_object('ok', true, 'inserted', v_inserted);
end;
$$;

revoke all on function public.admin_delete_user(uuid), public.campusone_admin_sync_profiles() from public, anon;
grant execute on function public.admin_delete_user(uuid), public.campusone_admin_sync_profiles() to authenticated;
