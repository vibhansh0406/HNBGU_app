-- Keep existing moderation behavior, restoring the two academic delete targets
-- through a permission-checked route compatible with already installed APKs.
do $migration$
begin
  if to_regprocedure('public.admin_moderate_content_pre_academic_delete(text,text,text)') is null then
    alter function public.admin_moderate_content(text,text,text)
      rename to admin_moderate_content_pre_academic_delete;
  end if;
end $migration$;
revoke all on function public.admin_moderate_content_pre_academic_delete(text,text,text) from public, anon, authenticated;

create or replace function public.admin_moderate_content(p_target_type text,p_target_id text,p_action text)
returns jsonb language plpgsql security definer set search_path = public
as $function$
declare
  v_role text := public.campusone_caller_role();
  v_owner boolean := coalesce(public.campusone_is_owner(),false);
  v_profile public.profiles%rowtype;
  v_slot public.timetable_slots%rowtype;
  v_subject public.subjects%rowtype;
  v_scope text;
  v_now bigint := (extract(epoch from now())*1000)::bigint;
  v_found boolean;
begin
  if p_target_type is null or p_target_type not in ('SUBJECT','TIMETABLE_SLOT') or p_action is distinct from 'DELETE' then
    return public.admin_moderate_content_pre_academic_delete(p_target_type,p_target_id,p_action);
  end if;
  if coalesce(btrim(p_target_id),'') = '' then
    return jsonb_build_object('ok',false,'error','Missing content ID');
  end if;
  select * into v_profile from public.profiles where id=auth.uid();
  if not v_owner and not (
    coalesce(v_profile.is_suspended,false)=false
    and v_profile.id is not null
    and (v_role='ADMIN' or (v_role='MODERATOR' and v_profile.is_moderator_approved is true))
    and public.campusone_has_permission('MANAGE_TIMETABLE')
    and public.campusone_has_permission('MODERATE_REPORTS')
  ) then
    return jsonb_build_object('ok',false,'error','Not authorized to delete academic content');
  end if;

  if p_target_type='TIMETABLE_SLOT' then
    select * into v_slot from public.timetable_slots where id=p_target_id for update;
    v_found := found;
    if v_found then
      if not v_owner and v_role='MODERATOR' and not coalesce((
        v_slot.course_code is not distinct from v_profile.course_id
        and v_slot.semester is not distinct from v_profile.semester
        and upper(v_slot.section) is not distinct from upper(v_profile.section)
        and (
          (coalesce(v_slot.audience,'{}'::jsonb)='{}'::jsonb and v_slot.section_key=public.campusone_own_section_key())
          or (
            coalesce((v_slot.audience->>'isEntireUniversity')::boolean,false)=false
            and coalesce((v_slot.audience->>'allCampuses')::boolean,false)=false
            and coalesce((v_slot.audience->>'allCourses')::boolean,false)=false
            and coalesce((v_slot.audience->>'allSemesters')::boolean,false)=false
            and coalesce((v_slot.audience->>'allSections')::boolean,false)=false
            and v_slot.audience->'campuses'=jsonb_build_array(v_profile.college_name)
            and v_slot.audience->'courseIds'=jsonb_build_array(v_profile.course_id)
            and v_slot.audience->'semesters'=jsonb_build_array(v_profile.semester)
            and v_slot.audience->'sections'=jsonb_build_array(upper(v_profile.section))
          )
        )
      ),false) then
        return jsonb_build_object('ok',false,'error','Timetable slot is outside your assigned scope');
      end if;
      v_scope := v_slot.section_key;
      delete from public.timetable_slots where id=p_target_id;
      if v_slot.import_id is not null then
        update public.timetable_imports i set row_count=(select count(*) from public.timetable_slots s where s.import_id=i.id)
        where i.id=v_slot.import_id;
      end if;
    end if;
  else
    select * into v_subject from public.subjects where id=p_target_id for update;
    v_found := found;
    if v_found then
      if not v_owner and v_role='MODERATOR' and v_subject.section_key is distinct from public.campusone_own_section_key() then
        return jsonb_build_object('ok',false,'error','Subject is outside your assigned scope');
      end if;
      v_scope := v_subject.section_key;
      if exists(select 1 from public.timetable_slots where section_key=v_scope and subject_id=p_target_id) then
        return jsonb_build_object('ok',false,'error','Remove the scheduled classes before deleting this subject');
      end if;
      update public.subjects set is_enrolled=false,updated_at=v_now where id=p_target_id;
    end if;
  end if;

  -- A local-only or already removed ID can be cleared on the calling device.
  -- Do not create globally scoped tombstones for an ID absent from the server.
  if v_found then
    insert into public.campusone_content_tombstones(target_type,target_id,section_key,college_id,deleted_at,deleted_by)
    values(p_target_type,p_target_id,v_scope,null,v_now,auth.uid())
    on conflict(target_type,target_id) do update set section_key=excluded.section_key,college_id=null,deleted_at=excluded.deleted_at,deleted_by=excluded.deleted_by;
  end if;
  perform public.campusone_audit('admin_moderate_content',p_target_type,p_target_id,jsonb_build_object('action',p_action,'server_row_found',v_found));
  return jsonb_build_object('ok',true,'server_row_found',v_found);
end;
$function$;
revoke all on function public.admin_moderate_content(text,text,text) from public,anon;
grant execute on function public.admin_moderate_content(text,text,text) to authenticated,service_role;
