CREATE OR REPLACE FUNCTION public.admin_moderate_content(p_target_type text, p_target_id text, p_action text)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
declare
  v_role text := public.campusone_caller_role();
  v_owner boolean := coalesce(public.campusone_is_owner(),false);
  v_profile public.profiles%rowtype;
  v_slot public.timetable_slots%rowtype;
  v_subject public.subjects%rowtype;
  v_scope text;
  v_now bigint := (extract(epoch from now())*1000)::bigint;
  v_found boolean;
  v_table text;
  v_column text;
  v_permission text;
  v_count integer;
begin

  if (p_action='DELETE' and p_target_type in ('ASSIGNMENT','EXAM','SYLLABUS_TOPIC','DIRECTORY_CONTACT','CLUB','EVENT','LOST_FOUND','RESOURCE')) or (p_action='RESTORE' and p_target_type in ('CLUB','EVENT')) then
    select * into v_profile from public.profiles where id=auth.uid();
    if not v_owner and not coalesce((v_profile.id is not null and not coalesce(v_profile.is_suspended,false)
      and (v_role='ADMIN' or (v_role='MODERATOR' and v_profile.is_moderator_approved is true))
      and public.campusone_has_permission('MODERATE_REPORTS')),false) then
      return jsonb_build_object('ok',false,'error','Not authorized to delete shared content');
    end if;
    if coalesce(btrim(p_target_id),'')='' then return jsonb_build_object('ok',false,'error','Missing content ID'); end if;
    v_table := case p_target_type when 'ASSIGNMENT' then 'assignments' when 'EXAM' then 'exams'
      when 'SYLLABUS_TOPIC' then 'syllabus_topics' when 'DIRECTORY_CONTACT' then 'directory_contacts'
      when 'CLUB' then 'clubs' when 'EVENT' then 'campus_events' when 'LOST_FOUND' then 'lost_found_items'
      when 'RESOURCE' then 'study_resources' end;
    v_column := case when p_target_type in ('CLUB','EVENT','LOST_FOUND','DIRECTORY_CONTACT') then 'college_id' else 'section_key' end;
    v_permission := case when p_target_type in ('ASSIGNMENT','EXAM','SYLLABUS_TOPIC') then 'MANAGE_ASSIGNMENTS'
      when p_target_type in ('CLUB','EVENT') then 'MANAGE_EVENTS' else 'MODERATE_REPORTS' end;
    if not v_owner and v_role='MODERATOR' and (p_target_type='DIRECTORY_CONTACT' or not coalesce(public.campusone_has_permission(v_permission),false)) then
      return jsonb_build_object('ok',false,'error','Missing module permission');
    end if;
    execute format('select %I from public.%I where id=$1 for update',v_column,v_table) into v_scope using p_target_id;
    get diagnostics v_count = row_count;
    if v_count=0 and p_action='RESTORE' then
      return jsonb_build_object('ok',false,'error','Content not found');
    end if;
    if v_count > 0 then
      if not v_owner and v_role='MODERATOR' and not coalesce(
        case when v_column='college_id' then public.campusone_can_manage_college(v_scope,v_permission)
        else public.campusone_can_manage_section(v_scope,v_permission) end,false) then
        return jsonb_build_object('ok',false,'error','Content is outside your assigned scope');
      end if;
      if p_action='RESTORE' then
        return public.admin_moderate_content_pre_academic_delete(p_target_type,p_target_id,p_action);
      end if;
      if p_target_type='CLUB' and exists(select 1 from public.campus_events where club_id=p_target_id) then
        return jsonb_build_object('ok',false,'error','Delete or reassign the club events first');
      end if;
      execute format('delete from public.%I where id=$1',v_table) using p_target_id;
      insert into public.campusone_content_tombstones(target_type,target_id,section_key,college_id,deleted_at,deleted_by)
      values(p_target_type,p_target_id,case when v_column='section_key' then v_scope end,case when v_column='college_id' then v_scope end,v_now,auth.uid())
      on conflict(target_type,target_id) do update set section_key=excluded.section_key,college_id=excluded.college_id,deleted_at=excluded.deleted_at,deleted_by=excluded.deleted_by;
      update public.content_reports set status='RESOLVED',resolution='DELETE',reviewed_by=public.campusone_caller_email(),reviewed_at=v_now
      where target_type=p_target_type and target_id=p_target_id and status='PENDING';
    end if;
    perform public.campusone_audit('admin_moderate_content',p_target_type,p_target_id,jsonb_build_object('action',p_action,'server_row_found',v_count>0));
    return jsonb_build_object('ok',true,'server_row_found',v_count>0);
  end if;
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
$function$
;
CREATE OR REPLACE FUNCTION public.campusone_list_deleted_content(p_section_key text, p_college_id text)
 RETURNS TABLE(target_type text, target_id text)
 LANGUAGE sql
 STABLE SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
  select t.target_type, t.target_id
    from public.campusone_content_tombstones t
   where auth.uid() is not null
     and exists (
       select 1 from public.profiles p
        where p.id = auth.uid() and p.college_id = p_college_id
     )
     and (
       p_section_key = 'global'
       or left(coalesce(p_section_key, ''), length(p_college_id) + 1) = p_college_id || '_'
     )
     and (
       t.college_id = p_college_id
       or t.section_key = p_section_key
       or t.section_key = 'global'
     );
$function$
;
alter table public.clubs add column if not exists logo_emoji_or_url text;
alter table public.campus_events add column if not exists club_name text, add column if not exists category text, add column if not exists event_date_formatted text;
alter table public.directory_contacts add column if not exists department text, add column if not exists designation text, add column if not exists office_hours text, add column if not exists is_emergency_or_important boolean;
alter table public.syllabus_topics add column if not exists unit_title text;
