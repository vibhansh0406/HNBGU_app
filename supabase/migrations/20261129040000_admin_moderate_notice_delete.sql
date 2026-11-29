create or replace function public.admin_moderate_content(
  p_target_type text,
  p_target_id text,
  p_action text
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_now bigint := (extract(epoch from now()) * 1000)::bigint;
  v_status text;
begin
  if not public.campusone_has_permission('MODERATE_REPORTS') then
    perform public.campusone_audit('admin_moderate_content', p_target_type, p_target_id,
      jsonb_build_object('action', p_action), 'DENIED');
    return jsonb_build_object('ok', false, 'error', 'Missing MODERATE_REPORTS permission');
  end if;

  if p_action not in ('HIDE', 'RESTORE', 'DELETE', 'DISMISS') then
    return jsonb_build_object('ok', false, 'error', 'Unknown action');
  end if;

  if p_target_type = 'RESOURCE' then
    if p_action = 'HIDE' then
      update public.study_resources set is_hidden = true, is_flagged = false, updated_at = v_now where id = p_target_id;
    elsif p_action = 'RESTORE' then
      update public.study_resources set is_hidden = false, is_flagged = false, updated_at = v_now where id = p_target_id;
    elsif p_action = 'DELETE' then
      delete from public.study_resources where id = p_target_id;
    else
      update public.study_resources set report_count = 0, is_flagged = false, updated_at = v_now where id = p_target_id;
    end if;
  elsif p_target_type = 'CLUB' then
    if p_action = 'HIDE' then
      update public.clubs set is_approved = false, is_flagged = true, updated_at = v_now where id = p_target_id;
    elsif p_action = 'RESTORE' then
      update public.clubs set is_approved = true, is_flagged = false, updated_at = v_now where id = p_target_id;
    elsif p_action = 'DELETE' then
      delete from public.clubs where id = p_target_id;
    else
      update public.clubs set is_flagged = false, updated_at = v_now where id = p_target_id;
    end if;
  elsif p_target_type = 'EVENT' then
    if p_action = 'HIDE' then
      update public.campus_events set is_approved = false, is_flagged = true, updated_at = v_now where id = p_target_id;
    elsif p_action = 'RESTORE' then
      update public.campus_events set is_approved = true, is_flagged = false, updated_at = v_now where id = p_target_id;
    elsif p_action = 'DELETE' then
      delete from public.campus_events where id = p_target_id;
    else
      update public.campus_events set report_count = 0, is_flagged = false, updated_at = v_now where id = p_target_id;
    end if;
  elsif p_target_type = 'LOST_FOUND' then
    if p_action = 'HIDE' then
      update public.lost_found_items set is_hidden = true, updated_at = v_now where id = p_target_id;
    elsif p_action = 'RESTORE' then
      update public.lost_found_items set is_hidden = false, updated_at = v_now where id = p_target_id;
    elsif p_action = 'DELETE' then
      delete from public.lost_found_items where id = p_target_id;
    else
      update public.lost_found_items set report_count = 0, updated_at = v_now where id = p_target_id;
    end if;
  elsif p_target_type = 'NOTICE' then
    if p_action <> 'DELETE' then
      return jsonb_build_object('ok', false, 'error', 'Only DELETE is supported for notices');
    end if;
    delete from public.notices where id = p_target_id;
  else
    return jsonb_build_object('ok', false, 'error', 'Unsupported target type');
  end if;

  v_status := case when p_action = 'DISMISS' then 'DISMISSED' else 'RESOLVED' end;

  update public.content_reports
     set status = v_status,
         resolution = p_action,
         reviewed_by = public.campusone_caller_email(),
         reviewed_at = v_now
   where target_type = p_target_type and target_id = p_target_id and status = 'PENDING';

  perform public.campusone_audit('admin_moderate_content', p_target_type, p_target_id,
    jsonb_build_object('action', p_action));

  return jsonb_build_object('ok', true);
end;
$$;
