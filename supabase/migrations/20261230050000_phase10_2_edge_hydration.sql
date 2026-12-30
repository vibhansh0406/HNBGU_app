-- Optional edge hydration: keep the v2 RLS-filtered order and exact full-row SHA-256.
-- Only title/body from the bounded public feed may be omitted. All other fields,
-- including the original audience and author metadata, remain authenticated.
CREATE OR REPLACE FUNCTION public.campusone_notice_manifest_v3(
  p_section text, p_known jsonb DEFAULT '{}'::jsonb, p_manifest_hash text DEFAULT NULL
) RETURNS jsonb
LANGUAGE plpgsql STABLE SECURITY INVOKER SET search_path = ''
AS $fn$
DECLARE
  manifest jsonb;
  result_rows jsonb;
BEGIN
  manifest := public.campusone_notice_manifest_v2(p_section,p_known,p_manifest_hash);
  IF manifest->>'unchanged' = 'true' THEN RETURN manifest; END IF;
  WITH edge_ids AS MATERIALIZED (
    SELECT id FROM public.campusone_public_notices(100)
  ), entries AS (
    SELECT item, ord, item->>'v' AS payload,
           CASE WHEN jsonb_typeof(item)='object' THEN (item->>'v')::jsonb END AS row_data
    FROM jsonb_array_elements(manifest->'rows') WITH ORDINALITY AS a(item,ord)
  ), parts AS (
    SELECT *, strpos(payload, ',"title":') AS title_at,
              strpos(payload, ',"attachment_url":') AS attachment_at
    FROM entries
  ), templates AS (
    SELECT *, left(payload,title_at+8) AS head, substring(payload FROM attachment_at) AS tail
    FROM parts
  )
  SELECT coalesce(jsonb_agg(
    CASE WHEN row_data->>'id' IN (SELECT id FROM edge_ids)
         AND title_at > 0 AND attachment_at > title_at
         AND (octet_length(payload)-octet_length(head)-octet_length(tail)) > 256
         AND payload = head || coalesce(to_json(row_data->>'title')::text,'null')
                      || ',"body":' || coalesce(to_json(row_data->>'body')::text,'null') || tail
    THEN jsonb_build_object('k',item->>'k','edge_id',row_data->>'id','head',head,'tail',tail)
    ELSE item END ORDER BY ord), '[]'::jsonb)
  INTO result_rows FROM templates;
  RETURN jsonb_set(manifest,'{rows}',result_rows);
END;
$fn$;
REVOKE ALL ON FUNCTION public.campusone_notice_manifest_v3(text,jsonb,text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.campusone_notice_manifest_v3(text,jsonb,text) TO authenticated;
NOTIFY pgrst, 'reload schema';

-- Optional calendar hydration; the authenticated RLS snapshot remains complete.
CREATE OR REPLACE FUNCTION public.campusone_calendar_edge_manifest()
RETURNS jsonb LANGUAGE sql STABLE SECURITY INVOKER SET search_path = ''
AS $fn$
  WITH feed AS MATERIALIZED (
    SELECT id,source_key,source_document_key,title,description,event_date,event_type,
           course_code,course_name,semester,audience,source_url,source_page_url,confidence,is_official,updated_at
    FROM public.academic_calendar_events ORDER BY event_date,id LIMIT 1001
  ), edge_ids AS MATERIALIZED (
    SELECT id FROM public.campusone_public_academic_calendar(200)
  ), entries AS (
    SELECT f.id,f.event_date,row_to_json(f)::text AS payload,to_json(f.title)::text AS title_json,to_json(f.description)::text AS description_json
    FROM feed f
  ), parts AS (
    SELECT *,strpos(payload, ',"title":') AS title_at,strpos(payload, ',"event_date":') AS date_at,
           encode(sha256(convert_to(payload,'UTF8')),'hex') AS k FROM entries
  ), templates AS (
    SELECT *,left(payload,title_at+8) AS head,substring(payload FROM date_at) AS tail FROM parts
  )
  SELECT CASE WHEN count(*)>1000 THEN NULL ELSE jsonb_build_object(
    'rows',coalesce(jsonb_agg(CASE WHEN id::text IN (SELECT id FROM edge_ids)
        AND title_at>0 AND date_at>title_at
        AND octet_length(payload)-octet_length(head)-octet_length(tail)>256
        AND payload=head||coalesce(title_json,'null')||',"description":'||coalesce(description_json,'null')||tail
      THEN jsonb_build_object('k',k,'edge_id',id::text,'head',head,'tail',tail)
      ELSE jsonb_build_object('k',k,'v',payload) END ORDER BY event_date,id),'[]'::jsonb),
    'm',encode(sha256(convert_to(coalesce(string_agg(k,',' ORDER BY event_date,id),''),'UTF8')),'hex')) END
  FROM templates;
$fn$;
REVOKE ALL ON FUNCTION public.campusone_calendar_edge_manifest() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.campusone_calendar_edge_manifest() TO authenticated;
NOTIFY pgrst, 'reload schema';