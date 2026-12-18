-- Caller RLS runs before the limit. A complete ordered manifest removes revoked
-- rows locally even when no new notice body was sent.
create or replace function public.campusone_notice_manifest(p_section text,p_known jsonb)
returns jsonb language sql stable security invoker set search_path=pg_catalog,public
as $$
  with feed as materialized (
    select id,section_key,title,body,attachment_url,attachment_type,is_pinned,is_hidden,
           category,priority,is_official,author_uid,author_name,author_role,created_at,
           audience,source_url,source_origin
    from public.notices
    where section_key in (p_section,'global')
      and created_at >= (extract(epoch from now())*1000)::bigint - 31536000000
    order by created_at desc,id limit 300
  ), entries as materialized (
    select f.id,f.created_at,row_to_json(f)::text as payload,
           encode(sha256(convert_to(row_to_json(f)::text,'UTF8')),'hex') as k
    from feed f
  )
  select jsonb_build_object('rows',coalesce(jsonb_agg(
    case when p_known ? k then jsonb_build_object('k',k)
         else jsonb_build_object('k',k,'v',payload) end
    order by created_at desc,id),'[]'::jsonb))
  from entries;
$$;
revoke all on function public.campusone_notice_manifest(text,jsonb) from public,anon;
grant execute on function public.campusone_notice_manifest(text,jsonb) to authenticated;
