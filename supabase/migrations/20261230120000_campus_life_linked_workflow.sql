-- Campus-life contract: existing staff roles, explicit standalone events, per-account follows/RSVP.
create or replace function public.campusone_manage_campus_life(p_college text)
returns boolean language sql stable security definer set search_path = public as $$
 select coalesce(public.campusone_is_owner(),false) or exists (
   select 1 from public.profiles p where p.id=auth.uid() and not coalesce(p.is_suspended,false)
   and (p.role='ADMIN' or (p.role='MODERATOR' and p.is_moderator_approved is true
      and p.college_id=p_college and public.campusone_has_permission('MANAGE_EVENTS')))
 );
$$;
create or replace function public.campusone_read_campus_life(p_college text, p_approved boolean, p_flagged boolean, p_audience jsonb)
returns boolean language sql stable security definer set search_path=public as $$
 select public.campusone_manage_campus_life(p_college) or exists(
 select 1 from public.profiles p where p.id=auth.uid() and p.college_id=p_college
 and not coalesce(p.is_suspended,false) and p_approved is true and not coalesce(p_flagged,false)
 and (p_audience is null or (
 public.campusone_audience_target_is_valid(p_audience) and (
 p_audience->>'isEntireUniversity'='true' or (
 (p_audience->>'allCampuses'='true' or p_audience->'campuses' @> jsonb_build_array(p.college_name))
 and (p_audience->>'allCourses'='true' or p_audience->'courseIds' @> jsonb_build_array(p.course_id))
 and (p_audience->>'allSemesters'='true' or p_audience->'semesters' @> jsonb_build_array(p.semester))
 and (p_audience->>'allSections'='true' or p_audience->'sections' @> jsonb_build_array(upper(p.section)))
 )))));
$$;
revoke all on function public.campusone_manage_campus_life(text) from public,anon;
revoke all on function public.campusone_read_campus_life(text,boolean,boolean,jsonb) from public,anon;
grant execute on function public.campusone_manage_campus_life(text), public.campusone_read_campus_life(text,boolean,boolean,jsonb) to authenticated,service_role;
drop policy if exists campusone_read_clubs on public.clubs;
create policy campusone_read_clubs on public.clubs for select to authenticated using(public.campusone_read_campus_life(college_id,is_approved,is_flagged,null));
drop policy if exists campusone_read_campus_events on public.campus_events;
create policy campusone_read_campus_events on public.campus_events for select to authenticated using(public.campusone_read_campus_life(college_id,is_approved,is_flagged,audience));
drop policy if exists campusone_manage_clubs_insert on public.clubs;
create policy campusone_manage_clubs_insert on public.clubs for insert to authenticated with check(public.campusone_manage_campus_life(college_id));
drop policy if exists campusone_manage_clubs_update on public.clubs;
create policy campusone_manage_clubs_update on public.clubs for update to authenticated using(public.campusone_manage_campus_life(college_id)) with check(public.campusone_manage_campus_life(college_id));
drop policy if exists campusone_manage_events_insert on public.campus_events;
create policy campusone_manage_events_insert on public.campus_events for insert to authenticated with check(public.campusone_manage_campus_life(college_id));
drop policy if exists campusone_manage_events_update on public.campus_events;
create policy campusone_manage_events_update on public.campus_events for update to authenticated using(public.campusone_manage_campus_life(college_id)) with check(public.campusone_manage_campus_life(college_id));

-- Count-only internal updates must not revalidate the original publisher's audience against an RSVP actor.
drop trigger if exists campus_events_audience_scope_guard on public.campus_events;
create trigger campus_events_audience_scope_guard before insert or update of audience,college_id,club_id on public.campus_events
for each row execute function public.campusone_guard_audience_scope();
create or replace function public.campusone_guard_event_club()
returns trigger language plpgsql security definer set search_path=public as $$
declare v_name text;
begin
 if coalesce(btrim(new.club_id),'')='' then new.club_id:=''; new.club_name:=''; return new; end if;
 select name into v_name from public.clubs where id=new.club_id and college_id=new.college_id and is_approved and not coalesce(is_flagged,false) for key share;
 if not found then raise exception 'Select an approved club from this college or a standalone campus event'; end if;
 new.club_name:=v_name;
 return new;
end $$;
revoke all on function public.campusone_guard_event_club() from public,anon,authenticated;
drop trigger if exists campusone_event_club_guard on public.campus_events;
create trigger campusone_event_club_guard before insert or update of club_id,college_id,club_name on public.campus_events for each row execute function public.campusone_guard_event_club();
create index if not exists campus_events_club_id_idx on public.campus_events(club_id);
create index if not exists clubs_college_updated_idx on public.clubs(college_id,updated_at);
create or replace function public.campusone_guard_club_delete()
returns trigger language plpgsql security definer set search_path=public as $$
begin
 if exists(select 1 from public.campus_events where club_id=old.id) then raise exception 'Delete or reassign linked events first'; end if;
 return old;
end $$;
revoke all on function public.campusone_guard_club_delete() from public,anon,authenticated;
drop trigger if exists campusone_club_delete_guard on public.clubs;
create trigger campusone_club_delete_guard before delete on public.clubs for each row execute function public.campusone_guard_club_delete();

create table if not exists public.campusone_club_follows(
 club_id text not null references public.clubs(id) on delete cascade,
 user_id uuid not null references public.profiles(id) on delete cascade,
 updated_at bigint not null,
 primary key(club_id,user_id)
);
create index if not exists campusone_club_follows_user_idx on public.campusone_club_follows(user_id,club_id);
create table if not exists public.campusone_event_rsvps(
 event_id text not null references public.campus_events(id) on delete cascade,
 user_id uuid not null references public.profiles(id) on delete cascade,
 status text not null check(status in ('GOING','INTERESTED','NOT_GOING')),
 updated_at bigint not null,
 primary key(event_id,user_id)
);
create index if not exists campusone_event_rsvps_user_idx on public.campusone_event_rsvps(user_id,event_id);
alter table public.campusone_club_follows enable row level security;
alter table public.campusone_event_rsvps enable row level security;
revoke all on public.campusone_club_follows,public.campusone_event_rsvps from public,anon,authenticated;
grant select on public.campusone_club_follows,public.campusone_event_rsvps to authenticated;
drop policy if exists own_club_follows on public.campusone_club_follows;
create policy own_club_follows on public.campusone_club_follows for select to authenticated using(user_id=auth.uid());
drop policy if exists own_event_rsvps on public.campusone_event_rsvps;
create policy own_event_rsvps on public.campusone_event_rsvps for select to authenticated using(user_id=auth.uid());

create or replace function public.campusone_set_club_follow(p_club_id text,p_follow boolean)
returns jsonb language plpgsql security definer set search_path=public as $$
declare c public.clubs%rowtype; n integer; ts bigint:=(extract(epoch from clock_timestamp())*1000)::bigint;
begin
 select * into c from public.clubs where id=p_club_id for update;
 if not found or p_follow is null or not exists(select 1 from public.profiles p where p.id=auth.uid() and p.college_id=c.college_id and not coalesce(p.is_suspended,false))
 or not c.is_approved or coalesce(c.is_flagged,false) then return jsonb_build_object('ok',false,'error','Club unavailable'); end if;
 if p_follow then insert into public.campusone_club_follows values(c.id,auth.uid(),ts) on conflict(club_id,user_id) do nothing;
 else delete from public.campusone_club_follows where club_id=c.id and user_id=auth.uid(); end if;
 select count(*) into n from public.campusone_club_follows where club_id=c.id;
 update public.clubs set member_count=n where id=c.id and member_count is distinct from n;
 return jsonb_build_object('ok',true,'member_count',n,'is_followed_by_me',p_follow);
end $$;

create or replace function public.campusone_set_event_rsvp(p_event_id text,p_status text)
returns jsonb language plpgsql security definer set search_path=public as $$
declare e public.campus_events%rowtype; g integer; i integer; n integer; ts bigint:=(extract(epoch from clock_timestamp())*1000)::bigint;
begin
 if p_status is null or p_status not in ('NONE','GOING','INTERESTED','NOT_GOING') then return jsonb_build_object('ok',false,'error','Invalid RSVP'); end if;
 select * into e from public.campus_events where id=p_event_id for update;
 if not found or not e.is_approved or coalesce(e.is_flagged,false) or e.event_epoch_millis<ts
 or not exists(select 1 from public.profiles p where p.id=auth.uid() and p.college_id=e.college_id and not coalesce(p.is_suspended,false))
 or not public.campusone_read_campus_life(e.college_id,e.is_approved,e.is_flagged,e.audience) then return jsonb_build_object('ok',false,'error','Event unavailable'); end if;
 if p_status='NONE' then delete from public.campusone_event_rsvps where event_id=e.id and user_id=auth.uid();
 else insert into public.campusone_event_rsvps values(e.id,auth.uid(),p_status,ts)
 on conflict(event_id,user_id) do update set status=excluded.status,updated_at=excluded.updated_at where campusone_event_rsvps.status is distinct from excluded.status; end if;
 select count(*) filter(where status='GOING'),count(*) filter(where status='INTERESTED'),count(*) filter(where status='NOT_GOING') into g,i,n from public.campusone_event_rsvps where event_id=e.id;
 update public.campus_events set going_count=g,interested_count=i,not_going_count=n where id=e.id and (going_count,interested_count,not_going_count) is distinct from (g,i,n);
 return jsonb_build_object('ok',true,'going_count',g,'interested_count',i,'not_going_count',n,'my_rsvp_status',p_status);
end $$;
revoke all on function public.campusone_set_club_follow(text,boolean),public.campusone_set_event_rsvp(text,text) from public,anon;
grant execute on function public.campusone_set_club_follow(text,boolean),public.campusone_set_event_rsvp(text,text) to authenticated;

-- One bounded feed request, personal flags from the authenticated account only. No user list exposed.
create or replace function public.campusone_campus_life_feed(p_college_id text)
returns jsonb language sql stable security definer set search_path=public as $$
 with c as (
 select c.* from public.clubs c where c.college_id=p_college_id and public.campusone_read_campus_life(c.college_id,c.is_approved,c.is_flagged,null)
 order by c.name,c.id limit 501
 ), e as (
 select e.* from public.campus_events e where e.college_id=p_college_id and public.campusone_read_campus_life(e.college_id,e.is_approved,e.is_flagged,e.audience)
 order by case when e.event_epoch_millis >= extract(epoch from now())*1000 then 0 else 1 end,
 case when e.event_epoch_millis >= extract(epoch from now())*1000 then e.event_epoch_millis else -e.event_epoch_millis end,e.id limit 501
 )
 select jsonb_build_object('ok',auth.uid() is not null,
 'clubs_complete',(select count(*)<=500 from c),'events_complete',(select count(*)<=500 from e),
 'clubs',coalesce((select jsonb_agg(to_jsonb(c)||jsonb_build_object('is_followed_by_me',exists(select 1 from public.campusone_club_follows f where f.club_id=c.id and f.user_id=auth.uid()))) from c),'[]'::jsonb),
 'events',coalesce((select jsonb_agg(to_jsonb(e)||jsonb_build_object('club_name',coalesce((select name from public.clubs c where c.id=e.club_id),e.club_name),'my_rsvp_status',coalesce((select status from public.campusone_event_rsvps r where r.event_id=e.id and r.user_id=auth.uid()),'NONE'))) from e),'[]'::jsonb));
$$;
revoke all on function public.campusone_campus_life_feed(text) from public,anon;
grant execute on function public.campusone_campus_life_feed(text) to authenticated;

-- Extend existing fingerprint without replacing unrelated release/staging optimizations or defaults.
do $migration$
declare def text:=pg_get_functiondef('public.campusone_sync_fingerprint(text,text)'::regprocedure);
begin
 if position('''clubs''' in def)=0 then
 def:=replace(def,'''campus_events'',','''clubs'', (select case when count(*)=0 then ''empty'' else md5(count(*)::text || '':'' || coalesce(sum(updated_at),0)::text) end from public.clubs where college_id=p_college_id), ''campus_events'',');
 end if;
 if position('''syllabus_topics''' in def)=0 then
 def:=replace(def,'''campus_events'',','''syllabus_topics'', (select case when count(*)=0 then ''empty'' else md5(count(*)::text || '':'' || coalesce(sum(updated_at),0)::text) end from public.syllabus_topics where section_key in (p_section_key,''global'')), ''campus_events'',');
 end if;
 if position('''directory_contacts''' in def)=0 then
 def:=replace(def,'''campus_events'',','''directory_contacts'', (select coalesce(md5(string_agg(md5(to_jsonb(d)::text),'''' order by d.id)),''empty'') from public.directory_contacts d where college_id=p_college_id), ''campus_events'',');
 end if;
 if position('''clubs''' in def)=0 or position('''syllabus_topics''' in def)=0 or position('''directory_contacts''' in def)=0 then raise exception 'Could not extend sync fingerprint'; end if;
 execute def;
end $migration$;

-- Repair ordered replay: the older academic migration can otherwise rename the shared wrapper as its own fallback.
CREATE OR REPLACE FUNCTION public.admin_moderate_content_pre_academic_delete(p_target_type text, p_target_id text, p_action text)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
declare
  v_now bigint := (extract(epoch from now()) * 1000)::bigint;
  v_status text;
  v_authorized boolean := false;
begin
  -- Do not trust the client UI. Only the single Super Admin identity and
  -- active, approved Moderator profiles may mutate shared content.
  v_authorized := public.campusone_is_owner()
    or (
      public.campusone_caller_role() = 'ADMIN'
      and public.campusone_has_permission('MODERATE_REPORTS')
      and exists (
        select 1 from public.profiles p
         where p.id = auth.uid()
           and p.role = 'ADMIN'
           and coalesce(p.is_suspended, false) is false
      )
    )
    or (
      public.campusone_caller_role() = 'MODERATOR'
      and public.campusone_has_permission('MODERATE_REPORTS')
      and exists (
        select 1 from public.profiles p
         where p.id = auth.uid()
           and p.role = 'MODERATOR'
           and p.is_moderator_approved is true
           and coalesce(p.is_suspended, false) is false
      )
    );

  if not v_authorized then
    perform public.campusone_audit(
      'admin_moderate_content',
      p_target_type,
      p_target_id,
      jsonb_build_object('action', p_action),
      'DENIED'
    );
    return jsonb_build_object('ok', false, 'error', 'Only Admin, Super Admin and approved Moderators may manage shared content');
  end if;

  if p_action not in ('HIDE', 'RESTORE', 'DELETE', 'DISMISS', 'PIN', 'UNPIN') then
    return jsonb_build_object('ok', false, 'error', 'Unknown moderation action');
  end if;

  if p_target_type = 'NOTICE' then
    if p_action = 'HIDE' then
      update public.notices set is_hidden = true where id::text = p_target_id;
    elsif p_action = 'RESTORE' then
      update public.notices set is_hidden = false where id::text = p_target_id;
    elsif p_action = 'PIN' then
      update public.notices set is_pinned = true where id::text = p_target_id;
    elsif p_action = 'UNPIN' then
      update public.notices set is_pinned = false where id::text = p_target_id;
    elsif p_action = 'DELETE' then
      delete from public.notices where id::text = p_target_id;
    else
      return jsonb_build_object('ok', false, 'error', 'DISMISS is not supported for notices');
    end if;
    if not found then
      return jsonb_build_object('ok', false, 'error', 'Notice not found');
    end if;

  elsif p_target_type = 'RESOURCE' then
    if p_action = 'HIDE' then
      update public.study_resources set is_hidden = true, is_flagged = false, updated_at = v_now where id = p_target_id;
    elsif p_action = 'RESTORE' then
      update public.study_resources set is_hidden = false, is_flagged = false, updated_at = v_now where id = p_target_id;
    elsif p_action = 'PIN' then
      update public.study_resources set is_pinned = true, updated_at = v_now where id = p_target_id;
    elsif p_action = 'UNPIN' then
      update public.study_resources set is_pinned = false, updated_at = v_now where id = p_target_id;
    elsif p_action = 'DELETE' then
      delete from public.study_resources where id = p_target_id;
    else
      update public.study_resources
         set report_count = 0, is_flagged = false, updated_at = v_now
       where id = p_target_id;
    end if;
    if not found then
      return jsonb_build_object('ok', false, 'error', 'Resource not found');
    end if;

  elsif p_target_type = 'CLUB' then
    if p_action = 'HIDE' then
      update public.clubs set is_approved = false, is_flagged = true, updated_at = v_now where id = p_target_id;
    elsif p_action = 'RESTORE' then
      update public.clubs set is_approved = true, is_flagged = false, updated_at = v_now where id = p_target_id;
    elsif p_action = 'DELETE' then
      delete from public.clubs where id = p_target_id;
    elsif p_action = 'DISMISS' then
      update public.clubs set is_flagged = false, updated_at = v_now where id = p_target_id;
    else
      return jsonb_build_object('ok', false, 'error', 'Pin actions are not supported for clubs');
    end if;

  elsif p_target_type = 'EVENT' then
    if p_action = 'HIDE' then
      update public.campus_events set is_approved = false, is_flagged = true, updated_at = v_now where id = p_target_id;
    elsif p_action = 'RESTORE' then
      update public.campus_events set is_approved = true, is_flagged = false, updated_at = v_now where id = p_target_id;
    elsif p_action = 'DELETE' then
      delete from public.campus_events where id = p_target_id;
    elsif p_action = 'DISMISS' then
      update public.campus_events set is_flagged = false, updated_at = v_now where id = p_target_id;
    else
      return jsonb_build_object('ok', false, 'error', 'Pin actions are not supported for events');
    end if;

  elsif p_target_type = 'LOST_FOUND' then
    if p_action = 'HIDE' then
      update public.lost_found_items set is_hidden = true, updated_at = v_now where id = p_target_id;
    elsif p_action = 'RESTORE' then
      update public.lost_found_items set is_hidden = false, updated_at = v_now where id = p_target_id;
    elsif p_action = 'DELETE' then
      delete from public.lost_found_items where id = p_target_id;
    elsif p_action = 'DISMISS' then
      update public.lost_found_items set report_count = 0, updated_at = v_now where id = p_target_id;
    else
      return jsonb_build_object('ok', false, 'error', 'Pin actions are not supported for lost and found');
    end if;

  else
    return jsonb_build_object('ok', false, 'error', 'Unsupported moderation target');
  end if;

  if p_action in ('HIDE', 'RESTORE', 'DELETE', 'DISMISS') then
    v_status := case when p_action = 'DISMISS' then 'DISMISSED' else 'RESOLVED' end;
    update public.content_reports
       set status = v_status,
           resolution = p_action,
           reviewed_by = public.campusone_caller_email(),
           reviewed_at = v_now
     where target_type = p_target_type
       and target_id = p_target_id
       and status = 'PENDING';
  end if;

  perform public.campusone_audit(
    'admin_moderate_content',
    p_target_type,
    p_target_id,
    jsonb_build_object('action', p_action)
  );
  return jsonb_build_object('ok', true);
end;
$function$
;
revoke all on function public.admin_moderate_content_pre_academic_delete(text,text,text) from public,anon,authenticated;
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
revoke all on function public.admin_moderate_content(text,text,text) from public,anon;
grant execute on function public.admin_moderate_content(text,text,text) to authenticated,service_role;
