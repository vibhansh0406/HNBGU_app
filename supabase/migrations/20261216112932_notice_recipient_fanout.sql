-- CampusOne: fan out manual notice inbox rows and push audiences to every eligible role.
-- Students/CRs follow the selected academic scope; approved Moderators receive
-- notices for the relevant HNBGU campus; Admin and Super Admin receive the
-- operational copy. Suspended/unapproved staff are never recipients.

create or replace function public.campusone_notice_notify()
returns trigger
language plpgsql
security definer
set search_path = pg_catalog, public
as $function$
declare
  v_now bigint := (extract(epoch from now()) * 1000)::bigint;
  v_author_id uuid;
  v_college_id text;
  v_uses_new_audience boolean;
begin
  -- Automated official notices use the idempotent digest outbox instead.
  if coalesce(new.source_origin, '') = 'HNBGU_AUTO' then
    return null;
  end if;

  v_author_id := case
    when new.author_uid ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
      then new.author_uid::uuid
    else new.posted_by
  end;

  select p.college_id
    into v_college_id
    from public.profiles p
   where p.id = v_author_id;

  if v_college_id is null then
    raise exception 'Notice author must have a valid college profile';
  end if;

  v_uses_new_audience := coalesce(new.audience, '{}'::jsonb) ?| array[
    'isEntireUniversity', 'allCampuses', 'campuses',
    'allCourses', 'courseIds', 'allSemesters', 'semesters',
    'allSections', 'sections'
  ];

  insert into public.notifications (
    id, user_id, type, title, body, target_type, target_id, is_read, created_at
  )
  select
    'notice_' || new.id::text || '_' || p.id::text,
    p.id,
    case when coalesce(new.is_official, false) then 'ANNOUNCEMENT' else 'NOTICE' end,
    coalesce(new.title, ''),
    left(coalesce(new.body, ''), 200),
    'NOTICE',
    new.id::text,
    false,
    v_now
  from public.profiles p
  where p.college_id = v_college_id
    and coalesce(p.is_suspended, false) is false
    and (
      p.role = 'STUDENT'
      or p.role = 'SUPER_ADMIN'
      or (p.role = 'ADMIN' and p.verified_role is true)
      or (p.role = 'MODERATOR' and p.is_moderator_approved is true)
      or (p.role = 'CR' and p.verified_role is true)
    )
    and (
      p.role in ('ADMIN', 'SUPER_ADMIN', 'MODERATOR')
      or coalesce(new.section_key, 'global') = 'global'
      or coalesce(new.section_key, '') =
        p.college_id || '_' || p.course_id || '_sem' || p.semester || '_sec' || p.section
    )
    and (
      case when v_uses_new_audience then
        case
          when p.role in ('ADMIN', 'SUPER_ADMIN') then true
          when p.role = 'MODERATOR' then
            coalesce((new.audience ->> 'isEntireUniversity')::boolean, false)
            or coalesce((new.audience ->> 'allCampuses')::boolean, false)
            or (coalesce(new.audience -> 'campuses', '[]'::jsonb) ? p.college_name)
          else
            coalesce((new.audience ->> 'isEntireUniversity')::boolean, false)
            or (
              (
                coalesce((new.audience ->> 'allCampuses')::boolean, false)
                or (coalesce(new.audience -> 'campuses', '[]'::jsonb) ? p.college_name)
              )
              and (
                coalesce((new.audience ->> 'allCourses')::boolean, false)
                or (coalesce(new.audience -> 'courseIds', '[]'::jsonb) ? p.course_id)
              )
              and (
                coalesce((new.audience ->> 'allSemesters')::boolean, false)
                or exists (
                  select 1
                    from jsonb_array_elements_text(coalesce(new.audience -> 'semesters', '[]'::jsonb)) s(value)
                   where s.value = p.semester::text
                )
              )
              and (
                coalesce((new.audience ->> 'allSections')::boolean, false)
                or (coalesce(new.audience -> 'sections', '[]'::jsonb) ? upper(p.section))
              )
            )
        end
      else
        case
          when p.role in ('ADMIN', 'SUPER_ADMIN', 'MODERATOR') then true
          else
            (coalesce(jsonb_array_length(new.audience -> 'courses'), 0) = 0
              or (new.audience -> 'courses') ? p.course_id)
            and (coalesce(jsonb_array_length(new.audience -> 'semesters'), 0) = 0
              or (new.audience -> 'semesters') ? p.semester::text)
            and (coalesce(jsonb_array_length(new.audience -> 'years'), 0) = 0
              or (new.audience -> 'years') ? (((p.semester + 1) / 2)::text))
            and (coalesce(jsonb_array_length(new.audience -> 'sections'), 0) = 0
              or (new.audience -> 'sections') ? upper(p.section))
            and (coalesce(jsonb_array_length(new.audience -> 'subjects'), 0) = 0
              or exists (
                select 1
                  from public.subjects s
                 where s.id in (select jsonb_array_elements_text(new.audience -> 'subjects'))
                   and s.section_key =
                     p.college_id || '_' || p.course_id || '_sem' || p.semester || '_sec' || p.section
              ))
        end
      end
    )
  on conflict (id) do nothing;

  return null;
end;
$function$;

-- Backfill only still-visible manual notices from the last 30 days. This is
-- inbox-only: it does not replay FCM pushes or create duplicate rows.
insert into public.notifications (
  id, user_id, type, title, body, target_type, target_id, is_read, created_at
)
select
  'notice_' || n.id::text || '_' || p.id::text,
  p.id,
  case when coalesce(n.is_official, false) then 'ANNOUNCEMENT' else 'NOTICE' end,
  coalesce(n.title, ''),
  left(coalesce(n.body, ''), 200),
  'NOTICE',
  n.id::text,
  false,
  (extract(epoch from now()) * 1000)::bigint
from public.notices n
join public.profiles a
  on a.id = case
    when n.author_uid ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
      then n.author_uid::uuid
    else n.posted_by
  end
join public.profiles p
  on p.college_id = a.college_id
where n.source_origin <> 'HNBGU_AUTO'
  and n.notify_students is true
  and n.is_hidden is false
  and n.created_at >= ((extract(epoch from now()) - 30 * 24 * 60 * 60) * 1000)::bigint
  and coalesce(p.is_suspended, false) is false
  and (
    p.role = 'STUDENT'
    or p.role = 'SUPER_ADMIN'
    or (p.role = 'ADMIN' and p.verified_role is true)
    or (p.role = 'MODERATOR' and p.is_moderator_approved is true)
    or (p.role = 'CR' and p.verified_role is true)
  )
  and (
    p.role in ('ADMIN', 'SUPER_ADMIN', 'MODERATOR')
    or coalesce(n.section_key, 'global') = 'global'
    or coalesce(n.section_key, '') =
      p.college_id || '_' || p.course_id || '_sem' || p.semester || '_sec' || p.section
  )
  and (
    case when coalesce(n.audience, '{}'::jsonb) ?| array[
      'isEntireUniversity', 'allCampuses', 'campuses',
      'allCourses', 'courseIds', 'allSemesters', 'semesters',
      'allSections', 'sections'
    ] then
      case
        when p.role in ('ADMIN', 'SUPER_ADMIN') then true
        when p.role = 'MODERATOR' then
          coalesce((n.audience ->> 'isEntireUniversity')::boolean, false)
          or coalesce((n.audience ->> 'allCampuses')::boolean, false)
          or (coalesce(n.audience -> 'campuses', '[]'::jsonb) ? p.college_name)
        else
          coalesce((n.audience ->> 'isEntireUniversity')::boolean, false)
          or (
            (
              coalesce((n.audience ->> 'allCampuses')::boolean, false)
              or (coalesce(n.audience -> 'campuses', '[]'::jsonb) ? p.college_name)
            )
            and (
              coalesce((n.audience ->> 'allCourses')::boolean, false)
              or (coalesce(n.audience -> 'courseIds', '[]'::jsonb) ? p.course_id)
            )
            and (
              coalesce((n.audience ->> 'allSemesters')::boolean, false)
              or exists (
                select 1 from jsonb_array_elements_text(coalesce(n.audience -> 'semesters', '[]'::jsonb)) s(value)
                where s.value = p.semester::text
              )
            )
            and (
              coalesce((n.audience ->> 'allSections')::boolean, false)
              or (coalesce(n.audience -> 'sections', '[]'::jsonb) ? upper(p.section))
            )
          )
      end
    else
      case when p.role in ('ADMIN', 'SUPER_ADMIN', 'MODERATOR') then true
      else
        (coalesce(jsonb_array_length(n.audience -> 'courses'), 0) = 0 or (n.audience -> 'courses') ? p.course_id)
        and (coalesce(jsonb_array_length(n.audience -> 'semesters'), 0) = 0 or (n.audience -> 'semesters') ? p.semester::text)
        and (coalesce(jsonb_array_length(n.audience -> 'years'), 0) = 0 or (n.audience -> 'years') ? (((p.semester + 1) / 2)::text))
        and (coalesce(jsonb_array_length(n.audience -> 'sections'), 0) = 0 or (n.audience -> 'sections') ? upper(p.section))
        and (coalesce(jsonb_array_length(n.audience -> 'subjects'), 0) = 0 or exists (
          select 1 from public.subjects s
          where s.id in (select jsonb_array_elements_text(n.audience -> 'subjects'))
            and s.section_key = p.college_id || '_' || p.course_id || '_sem' || p.semester || '_sec' || p.section
        ))
      end
    end
  )
on conflict (id) do nothing;

notify pgrst, 'reload schema';
