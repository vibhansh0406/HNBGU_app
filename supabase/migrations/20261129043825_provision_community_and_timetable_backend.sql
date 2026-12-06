-- CampusOne: provision missing Community and timetable-import backend objects.
-- Idempotent; preserves existing app data and keeps Storage buckets private.

-- ---- Community feed ------------------------------------------------------
create table if not exists public.community_posts (
  id text primary key,
  college_id text not null default 'hnbgu',
  author_uid uuid not null references auth.users(id) on delete cascade,
  author_name text not null default 'Student',
  author_role text not null default 'STUDENT',
  category text not null default 'GENERAL',
  title text not null default '',
  body text not null default '',
  like_count integer not null default 0,
  comment_count integer not null default 0,
  report_count integer not null default 0,
  is_hidden boolean not null default false,
  created_at bigint not null default 0,
  updated_at bigint not null default 0,
  constraint community_posts_category_check
    check (category in ('GENERAL','ACADEMIC','CAMPUS_LIFE','QUESTION','ANNOUNCEMENT'))
);

create table if not exists public.community_comments (
  id text primary key,
  post_id text not null references public.community_posts(id) on delete cascade,
  author_uid uuid not null references auth.users(id) on delete cascade,
  author_name text not null default 'Student',
  author_role text not null default 'STUDENT',
  body text not null default '',
  is_hidden boolean not null default false,
  created_at bigint not null default 0
);

create table if not exists public.community_likes (
  post_id text not null references public.community_posts(id) on delete cascade,
  user_id uuid not null references auth.users(id) on delete cascade,
  created_at bigint not null default 0,
  primary key (post_id, user_id)
);

create index if not exists community_posts_feed_idx
  on public.community_posts (college_id, created_at desc);
create index if not exists community_posts_category_idx
  on public.community_posts (category, created_at desc);
create index if not exists community_posts_author_idx
  on public.community_posts (author_uid, created_at desc);
create index if not exists community_comments_post_idx
  on public.community_comments (post_id, created_at);
create index if not exists community_likes_post_idx
  on public.community_likes (post_id);

create or replace function public.campusone_guard_community_post()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  v_now bigint := (extract(epoch from now()) * 1000)::bigint;
  v_author public.profiles%rowtype;
begin
  if tg_op = 'INSERT' then
    new.created_at := coalesce(nullif(new.created_at, 0), v_now);
    new.updated_at := v_now;
    new.like_count := 0;
    new.comment_count := 0;
    new.report_count := 0;
    new.is_hidden := false;
    if auth.uid() is not null then
      select * into v_author from public.profiles where id = auth.uid();
      if not found then
        raise exception 'Complete your profile before posting';
      end if;
      new.author_uid := auth.uid();
      new.author_name := coalesce(nullif(v_author.full_name, ''), 'Student');
      new.author_role := coalesce(nullif(v_author.role, ''), 'STUDENT');
    end if;
    return new;
  end if;

  new.author_uid := old.author_uid;
  new.author_name := old.author_name;
  new.author_role := old.author_role;
  new.college_id := old.college_id;
  new.created_at := old.created_at;
  new.updated_at := v_now;
  if auth.uid() is not null and not public.campusone_has_permission('MODERATE_REPORTS') then
    new.like_count := old.like_count;
    new.comment_count := old.comment_count;
    new.report_count := old.report_count;
    new.is_hidden := old.is_hidden;
  end if;
  return new;
end;
$$;

create or replace function public.campusone_guard_community_comment()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  v_author public.profiles%rowtype;
begin
  if tg_op = 'INSERT' then
    new.created_at := coalesce(nullif(new.created_at, 0),
      (extract(epoch from now()) * 1000)::bigint);
    new.is_hidden := false;
    if auth.uid() is not null then
      select * into v_author from public.profiles where id = auth.uid();
      if not found then
        raise exception 'Complete your profile before commenting';
      end if;
      new.author_uid := auth.uid();
      new.author_name := coalesce(nullif(v_author.full_name, ''), 'Student');
      new.author_role := coalesce(nullif(v_author.role, ''), 'STUDENT');
    end if;
    return new;
  end if;

  new.post_id := old.post_id;
  new.author_uid := old.author_uid;
  new.author_name := old.author_name;
  new.author_role := old.author_role;
  new.created_at := old.created_at;
  if auth.uid() is not null and not public.campusone_has_permission('MODERATE_REPORTS') then
    new.is_hidden := old.is_hidden;
  end if;
  return new;
end;
$$;

drop trigger if exists community_posts_guard on public.community_posts;
create trigger community_posts_guard
  before insert or update on public.community_posts
  for each row execute function public.campusone_guard_community_post();

drop trigger if exists community_comments_guard on public.community_comments;
create trigger community_comments_guard
  before insert or update on public.community_comments
  for each row execute function public.campusone_guard_community_comment();

create or replace function public.campusone_community_like_sync()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  v_post public.community_posts%rowtype;
begin
  if tg_op = 'INSERT' then
    select * into v_post from public.community_posts where id = new.post_id;
    update public.community_posts
       set like_count = (select count(*) from public.community_likes where post_id = new.post_id)
     where id = new.post_id;
    if found and v_post.author_uid <> new.user_id then
      perform public.campusone_notify(
        v_post.author_uid, 'COMMUNITY_LIKE', 'New like on your post',
        left(v_post.title, 120), 'POST', v_post.id,
        'like_' || new.post_id || '_' || new.user_id::text);
    end if;
  else
    update public.community_posts
       set like_count = (select count(*) from public.community_likes where post_id = old.post_id)
     where id = old.post_id;
  end if;
  return null;
end;
$$;

create or replace function public.campusone_community_comment_sync()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  v_post public.community_posts%rowtype;
  v_profile public.profiles%rowtype;
  v_mentioned public.profiles%rowtype;
begin
  if tg_op = 'INSERT' then
    select * into v_post from public.community_posts where id = new.post_id;
    update public.community_posts
       set comment_count = (select count(*) from public.community_comments
                             where post_id = new.post_id and not is_hidden)
     where id = new.post_id;
    if found and not new.is_hidden then
      if v_post.author_uid <> new.author_uid then
        perform public.campusone_notify(
          v_post.author_uid, 'COMMUNITY_COMMENT', 'New comment on your post',
          left(new.body, 200), 'POST', v_post.id,
          'comment_' || new.id || '_' || v_post.author_uid::text);
      end if;
      select * into v_profile from public.profiles where id = new.author_uid;
      if found and v_profile.college_id is not null then
        for v_mentioned in
          select * from public.profiles p
           where p.id <> new.author_uid
             and p.college_id = v_profile.college_id
             and strpos(new.body, '@' || p.full_name) > 0
           limit 5
        loop
          perform public.campusone_notify(
            v_mentioned.id, 'COMMUNITY_MENTION', 'You were mentioned',
            left(new.body, 200), 'POST', v_post.id,
            'mention_' || new.id || '_' || v_mentioned.id::text);
        end loop;
      end if;
    end if;
  elsif tg_op = 'UPDATE' then
    update public.community_posts
       set comment_count = (select count(*) from public.community_comments
                             where post_id = new.post_id and not is_hidden)
     where id = new.post_id;
  else
    update public.community_posts
       set comment_count = (select count(*) from public.community_comments
                             where post_id = old.post_id and not is_hidden)
     where id = old.post_id;
  end if;
  return null;
end;
$$;

drop trigger if exists community_likes_sync on public.community_likes;
create trigger community_likes_sync
  after insert or delete on public.community_likes
  for each row execute function public.campusone_community_like_sync();

drop trigger if exists community_comments_sync on public.community_comments;
create trigger community_comments_sync
  after insert or delete or update of is_hidden on public.community_comments
  for each row execute function public.campusone_community_comment_sync();

alter table public.community_posts enable row level security;
alter table public.community_comments enable row level security;
alter table public.community_likes enable row level security;

drop policy if exists "community_posts_read" on public.community_posts;
create policy "community_posts_read" on public.community_posts
  for select to authenticated
  using (not is_hidden or public.campusone_has_permission('MODERATE_REPORTS'));

drop policy if exists "community_posts_insert" on public.community_posts;
create policy "community_posts_insert" on public.community_posts
  for insert to authenticated
  with check (author_uid = auth.uid());

drop policy if exists "community_posts_update_own" on public.community_posts;
create policy "community_posts_update_own" on public.community_posts
  for update to authenticated
  using (author_uid = auth.uid())
  with check (author_uid = auth.uid());

drop policy if exists "community_posts_delete_own" on public.community_posts;
create policy "community_posts_delete_own" on public.community_posts
  for delete to authenticated
  using (author_uid = auth.uid());

drop policy if exists "community_posts_admin" on public.community_posts;
create policy "community_posts_admin" on public.community_posts
  for all to authenticated
  using (public.campusone_has_permission('MODERATE_REPORTS'))
  with check (public.campusone_has_permission('MODERATE_REPORTS'));

drop policy if exists "community_comments_read" on public.community_comments;
create policy "community_comments_read" on public.community_comments
  for select to authenticated
  using (
    (not is_hidden or public.campusone_has_permission('MODERATE_REPORTS'))
    and exists (
      select 1 from public.community_posts p
       where p.id = community_comments.post_id
         and (not p.is_hidden or public.campusone_has_permission('MODERATE_REPORTS'))
    )
  );

drop policy if exists "community_comments_insert" on public.community_comments;
create policy "community_comments_insert" on public.community_comments
  for insert to authenticated
  with check (
    author_uid = auth.uid()
    and exists (select 1 from public.community_posts p where p.id = post_id and not p.is_hidden)
  );

drop policy if exists "community_comments_update_own" on public.community_comments;
create policy "community_comments_update_own" on public.community_comments
  for update to authenticated
  using (author_uid = auth.uid())
  with check (author_uid = auth.uid());

drop policy if exists "community_comments_delete_own" on public.community_comments;
create policy "community_comments_delete_own" on public.community_comments
  for delete to authenticated
  using (author_uid = auth.uid());

drop policy if exists "community_comments_admin" on public.community_comments;
create policy "community_comments_admin" on public.community_comments
  for all to authenticated
  using (public.campusone_has_permission('MODERATE_REPORTS'))
  with check (public.campusone_has_permission('MODERATE_REPORTS'));

drop policy if exists "community_likes_read" on public.community_likes;
create policy "community_likes_read" on public.community_likes
  for select to authenticated
  using (true);

drop policy if exists "community_likes_insert_own" on public.community_likes;
create policy "community_likes_insert_own" on public.community_likes
  for insert to authenticated
  with check (user_id = auth.uid());

drop policy if exists "community_likes_delete_own" on public.community_likes;
create policy "community_likes_delete_own" on public.community_likes
  for delete to authenticated
  using (user_id = auth.uid());

create or replace function public.admin_moderate_community(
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
    perform public.campusone_audit('admin_moderate_community', p_target_type, p_target_id,
      jsonb_build_object('action', p_action), 'DENIED');
    return jsonb_build_object('ok', false, 'error', 'Missing MODERATE_REPORTS permission');
  end if;

  if p_action not in ('HIDE', 'RESTORE', 'DELETE', 'DISMISS') then
    return jsonb_build_object('ok', false, 'error', 'Unknown action');
  end if;

  if p_target_type = 'POST' then
    if p_action = 'HIDE' then
      update public.community_posts set is_hidden = true, updated_at = v_now where id = p_target_id;
    elsif p_action = 'RESTORE' then
      update public.community_posts set is_hidden = false, updated_at = v_now where id = p_target_id;
    elsif p_action = 'DELETE' then
      delete from public.community_posts where id = p_target_id;
    else
      update public.community_posts set report_count = 0, updated_at = v_now where id = p_target_id;
    end if;
  elsif p_target_type = 'COMMENT' then
    if p_action = 'HIDE' then
      update public.community_comments set is_hidden = true where id = p_target_id;
    elsif p_action = 'RESTORE' then
      update public.community_comments set is_hidden = false where id = p_target_id;
    elsif p_action = 'DELETE' then
      delete from public.community_comments where id = p_target_id;
    end if;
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

  perform public.campusone_audit('admin_moderate_community', p_target_type, p_target_id,
    jsonb_build_object('action', p_action));

  return jsonb_build_object('ok', true);
end;
$$;

grant select on public.community_posts to authenticated;
grant select on public.community_comments to authenticated;
grant select on public.community_likes to authenticated;
grant select on public.notifications to authenticated;

grant insert, update, delete on public.community_posts to authenticated;
grant insert, update, delete on public.community_comments to authenticated;
grant insert, delete on public.community_likes to authenticated;
grant update, delete on public.notifications to authenticated;

revoke all on public.community_posts from anon;
revoke all on public.community_comments from anon;
revoke all on public.community_likes from anon;

revoke all on function public.campusone_guard_community_post() from public, anon, authenticated;
revoke all on function public.campusone_guard_community_comment() from public, anon, authenticated;
revoke all on function public.campusone_community_like_sync() from public, anon, authenticated;
revoke all on function public.campusone_community_comment_sync() from public, anon, authenticated;
revoke all on function public.campusone_record_community_delete_tombstone() from public, anon, authenticated;
revoke all on function public.admin_moderate_community(text, text, text) from public, anon;
grant execute on function public.admin_moderate_community(text, text, text) to authenticated;

drop trigger if exists community_likes_sync on public.community_likes;
create trigger community_likes_sync after insert or delete on public.community_likes
for each row execute function public.campusone_community_like_sync();
drop trigger if exists community_comments_sync on public.community_comments;
create trigger community_comments_sync after insert or delete or update of is_hidden on public.community_comments
for each row execute function public.campusone_community_comment_sync();
drop trigger if exists campusone_record_community_post_delete on public.community_posts;
create trigger campusone_record_community_post_delete after delete on public.community_posts
for each row execute function public.campusone_record_community_delete_tombstone();
drop trigger if exists campusone_record_community_comment_delete on public.community_comments;
create trigger campusone_record_community_comment_delete after delete on public.community_comments
for each row execute function public.campusone_record_community_delete_tombstone();
drop trigger if exists campusone_clear_community_post_tombstone on public.community_posts;
create trigger campusone_clear_community_post_tombstone after insert or update on public.community_posts
for each row execute function public.campusone_clear_content_tombstone('COMMUNITY_POST');
drop trigger if exists campusone_clear_community_comment_tombstone on public.community_comments;
create trigger campusone_clear_community_comment_tombstone after insert or update on public.community_comments
for each row execute function public.campusone_clear_content_tombstone('COMMUNITY_COMMENT');

-- New capability: timetable publication is administrator-only.
insert into public.admin_permissions (code, description, is_owner_only) values
  ('MANAGE_TIMETABLE', 'Upload, publish, replace and delete course timetables', false)
on conflict (code) do nothing;

insert into public.role_permissions (role, permission)
select 'ADMIN', 'MANAGE_TIMETABLE'
on conflict do nothing;

-- Timetable rows now carry their full academic scope so a student can only
-- receive the timetable that belongs to their profile.
alter table public.timetable_slots add column if not exists course_code text not null default '';
alter table public.timetable_slots add column if not exists course_name text not null default '';
alter table public.timetable_slots add column if not exists semester integer not null default 0;
alter table public.timetable_slots add column if not exists section text not null default '';
alter table public.timetable_slots add column if not exists academic_year text not null default '';
alter table public.timetable_slots add column if not exists import_id uuid;

create index if not exists timetable_scope_idx
  on public.timetable_slots (course_code, semester, section, academic_year);
create index if not exists timetable_course_name_idx
  on public.timetable_slots (course_name, semester, section, academic_year);
create index if not exists timetable_import_id_idx
  on public.timetable_slots (import_id);

create table if not exists public.timetable_imports (
  id uuid primary key default gen_random_uuid(),
  course_code text not null,
  course_name text not null default '',
  semester integer not null,
  section text not null default 'A',
  academic_year text not null,
  file_name text not null default '',
  row_count integer not null default 0,
  status text not null default 'PUBLISHED',
  uploaded_by uuid,
  uploaded_by_email text not null default '',
  created_at bigint not null default (extract(epoch from now()) * 1000)::bigint,
  replaced_at bigint not null default 0,
  constraint timetable_imports_status_check check (status in ('PUBLISHED','REPLACED')),
  constraint timetable_imports_semester_check check (semester between 1 and 12)
);

create index if not exists timetable_imports_scope_idx
  on public.timetable_imports (course_code, semester, section, academic_year, created_at desc);
create index if not exists timetable_imports_created_idx
  on public.timetable_imports (created_at desc);

alter table public.timetable_imports enable row level security;
drop policy if exists "campusone_read_timetable_imports" on public.timetable_imports;
create policy "campusone_read_timetable_imports" on public.timetable_imports
  for select to authenticated
  using (public.campusone_has_permission('MANAGE_TIMETABLE'));

-- No REST writes: publication and deletion go through the audited RPCs below.
revoke insert, update, delete on public.timetable_imports from anon, authenticated;
revoke insert, update, delete on public.timetable_slots from anon, authenticated;

drop policy if exists "campusone_read_timetable_slots" on public.timetable_slots;
drop policy if exists "campusone_staff_write_timetable_slots" on public.timetable_slots;

drop policy if exists "campusone_read_own_timetable" on public.timetable_slots;
create policy "campusone_read_own_timetable" on public.timetable_slots
  for select to authenticated
  using (
    public.campusone_has_permission('MANAGE_TIMETABLE')
    or exists (
      select 1
        from public.profiles p
       where p.id = auth.uid()
         and p.semester = timetable_slots.semester
         and upper(coalesce(p.section, '')) = upper(timetable_slots.section)
         and (
           p.course_id = timetable_slots.course_code
           or (p.course_name <> '' and p.course_name = timetable_slots.course_name)
         )
    )
  );

create or replace function public.campusone_publish_timetable(
  p_course_code text,
  p_course_name text,
  p_semester integer,
  p_section text,
  p_academic_year text,
  p_file_name text,
  p_slots jsonb
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_import_id uuid := gen_random_uuid();
  v_now bigint := (extract(epoch from now()) * 1000)::bigint;
  v_errors jsonb := '[]'::jsonb;
  v_row record;
  v_section_key text;
  v_count integer := 0;
  v_course_code text := btrim(coalesce(p_course_code, ''));
  v_course_name text := btrim(coalesce(p_course_name, ''));
  v_section text := upper(btrim(coalesce(p_section, '')));
  v_academic_year text := btrim(coalesce(p_academic_year, ''));
begin
  if not (public.campusone_is_owner() or public.campusone_has_permission('MANAGE_TIMETABLE')) then
    return jsonb_build_object('ok', false, 'error', 'Not authorized to publish timetables');
  end if;

  if v_course_code = '' then
    return jsonb_build_object('ok', false, 'error', 'course_code is required');
  end if;
  if p_semester is null or p_semester not between 1 and 12 then
    return jsonb_build_object('ok', false, 'error', 'semester must be between 1 and 12');
  end if;
  if v_section = '' then
    return jsonb_build_object('ok', false, 'error', 'section is required');
  end if;
  if v_academic_year !~ '^[0-9]{4}-[0-9]{2}$' then
    return jsonb_build_object('ok', false, 'error', 'academic_year must look like 2026-27');
  end if;
  if p_slots is null or jsonb_typeof(p_slots) <> 'array' or jsonb_array_length(p_slots) = 0 then
    return jsonb_build_object('ok', false, 'error', 'The CSV contains no timetable rows');
  end if;

  for v_row in
    select * from jsonb_to_recordset(p_slots) as x(
      row_no integer,
      day integer,
      subject_code text,
      subject_name text,
      start_time text,
      end_time text,
      room text
    )
  loop
    if v_row.day is null or v_row.day not between 1 and 7 then
      v_errors := v_errors || jsonb_build_array(jsonb_build_object(
        'row', coalesce(v_row.row_no, 0), 'error', 'Day must be between 1 (Monday) and 7 (Sunday)'));
    end if;
    if coalesce(v_row.subject_code, '') = '' then
      v_errors := v_errors || jsonb_build_array(jsonb_build_object(
        'row', coalesce(v_row.row_no, 0), 'error', 'subject_code is required'));
    end if;
    if coalesce(v_row.subject_name, '') = '' then
      v_errors := v_errors || jsonb_build_array(jsonb_build_object(
        'row', coalesce(v_row.row_no, 0), 'error', 'subject_name is required'));
    end if;
    if coalesce(v_row.start_time, '') !~ '^([01][0-9]|2[0-3]):[0-5][0-9]$' then
      v_errors := v_errors || jsonb_build_array(jsonb_build_object(
        'row', coalesce(v_row.row_no, 0), 'error', 'start_time must use HH:mm'));
    end if;
    if coalesce(v_row.end_time, '') !~ '^([01][0-9]|2[0-3]):[0-5][0-9]$' then
      v_errors := v_errors || jsonb_build_array(jsonb_build_object(
        'row', coalesce(v_row.row_no, 0), 'error', 'end_time must use HH:mm'));
    end if;
    if coalesce(v_row.start_time, '') <> ''
       and coalesce(v_row.end_time, '') <> ''
       and v_row.end_time <= v_row.start_time then
      v_errors := v_errors || jsonb_build_array(jsonb_build_object(
        'row', coalesce(v_row.row_no, 0), 'error', 'end_time must be after start_time'));
    end if;
  end loop;

  if jsonb_array_length(v_errors) > 0 then
    return jsonb_build_object('ok', false, 'error', 'Validation failed', 'errors', v_errors);
  end if;

  if exists (
    select 1
      from jsonb_to_recordset(p_slots) as x(
        row_no integer, day integer, subject_code text, subject_name text,
        start_time text, end_time text, room text)
     group by x.day, x.start_time
    having count(*) > 1
  ) then
    return jsonb_build_object('ok', false, 'error', 'Duplicate day/start_time entries in the CSV');
  end if;

  v_section_key := lower(v_course_code) || '_sem' || p_semester || '_sec' || v_section;

  update public.timetable_imports
     set status = 'REPLACED', replaced_at = v_now
   where course_code = v_course_code
     and semester = p_semester
     and upper(section) = v_section
     and academic_year = v_academic_year
     and status = 'PUBLISHED';

  delete from public.timetable_slots
   where course_code = v_course_code
     and semester = p_semester
     and upper(section) = v_section
     and academic_year = v_academic_year;

  insert into public.timetable_imports (
    id, course_code, course_name, semester, section, academic_year,
    file_name, row_count, status, uploaded_by, uploaded_by_email, created_at
  ) values (
    v_import_id, v_course_code, v_course_name, p_semester, v_section, v_academic_year,
    coalesce(p_file_name, ''), jsonb_array_length(p_slots), 'PUBLISHED',
    auth.uid(), public.campusone_caller_email(), v_now
  );

  insert into public.timetable_slots (
    id, section_key, subject_id, subject_name, subject_code,
    room_number, day_of_week, start_time, end_time, is_elective, updated_at,
    course_code, course_name, semester, section, academic_year, import_id
  )
  select v_import_id::text || '_' || row_number() over (order by x.row_no),
         v_section_key,
         coalesce(x.subject_code, ''),
         coalesce(x.subject_name, ''),
         coalesce(x.subject_code, ''),
         coalesce(x.room, ''),
         x.day,
         x.start_time,
         x.end_time,
         false,
         v_now,
         v_course_code,
         v_course_name,
         p_semester,
         v_section,
         v_academic_year,
         v_import_id
    from jsonb_to_recordset(p_slots) as x(
      row_no integer, day integer, subject_code text, subject_name text,
      start_time text, end_time text, room text);

  get diagnostics v_count = row_count;

  perform public.campusone_audit(
    'timetable_publish', 'timetable_import', v_import_id::text,
    jsonb_build_object(
      'courseCode', v_course_code,
      'courseName', v_course_name,
      'semester', p_semester,
      'section', v_section,
      'academicYear', v_academic_year,
      'rowCount', v_count
    ),
    'SUCCESS'
  );

  return jsonb_build_object(
    'ok', true,
    'importId', v_import_id,
    'rowCount', v_count,
    'sectionKey', v_section_key
  );
exception when others then
  return jsonb_build_object('ok', false, 'error', SQLERRM);
end;
$$;

create or replace function public.campusone_delete_timetable(p_import_id uuid)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_import public.timetable_imports%rowtype;
begin
  if not (public.campusone_is_owner() or public.campusone_has_permission('MANAGE_TIMETABLE')) then
    return jsonb_build_object('ok', false, 'error', 'Not authorized to delete timetables');
  end if;

  select * into v_import from public.timetable_imports where id = p_import_id;
  if not found then
    return jsonb_build_object('ok', false, 'error', 'Timetable upload not found');
  end if;

  delete from public.timetable_slots where import_id = p_import_id;
  delete from public.timetable_imports where id = p_import_id;

  perform public.campusone_audit(
    'timetable_delete', 'timetable_import', p_import_id::text,
    jsonb_build_object(
      'courseCode', v_import.course_code,
      'semester', v_import.semester,
      'section', v_import.section,
      'academicYear', v_import.academic_year
    ),
    'SUCCESS'
  );

  return jsonb_build_object('ok', true);
end;
$$;

revoke execute on function public.campusone_publish_timetable(text, text, integer, text, text, text, jsonb) from public, anon;
revoke execute on function public.campusone_delete_timetable(uuid) from public, anon;
grant execute on function public.campusone_publish_timetable(text, text, integer, text, text, text, jsonb) to authenticated;
grant execute on function public.campusone_delete_timetable(uuid) to authenticated;

grant select on public.timetable_slots to authenticated;
grant select on public.timetable_imports to authenticated;
revoke all on function public.campusone_publish_timetable(text, text, integer, text, text, text, jsonb) from public, anon;
revoke all on function public.campusone_delete_timetable(uuid) from public, anon;
grant execute on function public.campusone_publish_timetable(text, text, integer, text, text, text, jsonb) to authenticated;
grant execute on function public.campusone_delete_timetable(uuid) to authenticated;
revoke all on function public.campusone_clear_content_tombstone() from public, anon, authenticated;
revoke all on function public.campusone_list_deleted_content(text, text) from public, anon;
grant execute on function public.campusone_list_deleted_content(text, text) to authenticated;
