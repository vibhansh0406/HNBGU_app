create or replace function public.campusone_recover_owner_admin()
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_uid uuid := auth.uid();
  v_email text := public.campusone_caller_email();
begin
  if v_uid is null or v_uid <> 'b2b52ade-0fcc-4e1d-9c39-ca284789c960'::uuid then
    return jsonb_build_object('ok', false, 'error', 'Owner identity required');
  end if;

  insert into public.profiles (id, email, role, is_suspended, is_moderator_approved, created_at, updated_at)
  values (v_uid, v_email, 'SUPER_ADMIN', false, true,
          (extract(epoch from now()) * 1000)::bigint,
          (extract(epoch from now()) * 1000)::bigint)
  on conflict (id) do update
    set role = 'SUPER_ADMIN',
        is_suspended = false,
        is_moderator_approved = true,
        updated_at = (extract(epoch from now()) * 1000)::bigint;

  perform public.campusone_audit('owner_recover_admin', 'profile', v_uid::text, '{}'::jsonb);
  return jsonb_build_object('ok', true, 'role', 'SUPER_ADMIN');
end;
$$;
