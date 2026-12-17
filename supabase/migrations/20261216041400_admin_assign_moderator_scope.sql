-- Allow an authorized Admin to assign the verified academic course scope
-- used by the Moderator hierarchy selector and server-side publish guards.

create or replace function public.admin_set_moderator_scope(
  p_uid uuid,
  p_scope text
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_target public.profiles%rowtype;
  v_scope text := btrim(coalesce(p_scope, ''));
  v_scope_normalized text;
  v_course_id_normalized text;
  v_course_name_normalized text;
begin
  if not public.campusone_has_permission('MANAGE_USERS') then
    perform public.campusone_audit(
      'admin_set_moderator_scope',
      'profile',
      p_uid::text,
      '{}'::jsonb,
      'DENIED'
    );
    return jsonb_build_object('ok', false, 'error', 'Missing MANAGE_USERS permission');
  end if;

  if v_scope = '' or length(v_scope) > 120 then
    return jsonb_build_object('ok', false, 'error', 'A valid course scope is required');
  end if;

  select * into v_target
    from public.profiles
   where id = p_uid
   for update;

  if v_target.id is null then
    return jsonb_build_object('ok', false, 'error', 'Moderator profile not found');
  end if;

  if v_target.role <> 'MODERATOR' then
    return jsonb_build_object('ok', false, 'error', 'Target account is not a Moderator');
  end if;

  v_scope_normalized := regexp_replace(
    regexp_replace(lower(v_scope), '(honours|honors|hons)', '', 'g'),
    '[^a-z0-9]', '', 'g'
  );
  v_course_id_normalized := regexp_replace(
    lower(btrim(coalesce(v_target.course_id, ''))),
    '[^a-z0-9]', '', 'g'
  );
  v_course_name_normalized := regexp_replace(
    regexp_replace(lower(btrim(coalesce(v_target.course_name, ''))), '(honours|honors|hons)', '', 'g'),
    '[^a-z0-9]', '', 'g'
  );

  if not (
    v_scope_normalized = v_course_id_normalized
    or (
      v_course_name_normalized <> ''
      and (
        v_scope_normalized = v_course_name_normalized
        or (length(v_scope_normalized) >= 8 and v_course_name_normalized like '%' || v_scope_normalized)
      )
    )
    or (v_scope_normalized in ('btechcs', 'btechcse') and v_target.course_id = 'btech_cse')
    or (v_scope_normalized in ('bsccomputerscience', 'bsccs') and v_target.course_id = 'bsc_cs')
  ) then
    return jsonb_build_object('ok', false, 'error', 'Scope must match the Moderator profile course');
  end if;

  update public.profiles
     set moderator_scope = v_scope,
         updated_at = (extract(epoch from now()) * 1000)::bigint
   where id = p_uid;

  perform public.campusone_audit(
    'admin_set_moderator_scope',
    'profile',
    p_uid::text,
    jsonb_build_object(
      'moderator_email', v_target.email,
      'course_id', v_target.course_id,
      'moderator_scope', v_scope
    )
  );

  return jsonb_build_object('ok', true);
end;
$$;

revoke execute on function public.admin_set_moderator_scope(uuid, text) from public, anon;
grant execute on function public.admin_set_moderator_scope(uuid, text) to authenticated;


-- Read the live Moderator roster for the Admin management screen.
create or replace function public.admin_list_moderators()
returns setof public.profiles
language plpgsql
security definer
set search_path = public
as $$
begin
  if not public.campusone_has_permission('MANAGE_USERS') then
    return;
  end if;

  return query
    select *
      from public.profiles
     where role = 'MODERATOR'
     order by full_name asc;
end;
$$;

revoke execute on function public.admin_list_moderators() from public, anon;
grant execute on function public.admin_list_moderators() to authenticated;
