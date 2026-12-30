BEGIN;
DO $$
BEGIN
 IF has_function_privilege('anon','public.campusone_notice_manifest_v3(text,jsonb,text)','EXECUTE') OR
    has_function_privilege('anon','public.campusone_calendar_edge_manifest()','EXECUTE') THEN
   RAISE EXCEPTION 'anonymous access to authenticated manifests';
 END IF;
END $$;
INSERT INTO auth.users(id,email) VALUES ('f9100000-0000-4000-8000-000000000001','p10-edge@example.invalid') ON CONFLICT DO NOTHING;
INSERT INTO public.profiles(id,email,role,college_id,college_name,course_id,semester,section)
VALUES ('f9100000-0000-4000-8000-000000000001','p10-edge@example.invalid','STUDENT','hnbgu','Birla Campus, Srinagar (Garhwal)','bsc_cs',3,'A') ON CONFLICT DO NOTHING;
ALTER TABLE public.notices DISABLE TRIGGER USER;
INSERT INTO public.notices(id,section_key,title,body,is_hidden,is_official,author_uid,created_at,audience,source_origin)
VALUES
 ('p10_edge_public','global','Public "quote" हिन्दी',repeat('Long public text ',100),false,true,'',(extract(epoch from now())*1000)::bigint,'{"isEntireUniversity":true}','HNBGU_AUTO'),
 ('p10_edge_private','global','Scoped private',repeat('Private body ',100),false,true,'',(extract(epoch from now())*1000)::bigint,'{"isEntireUniversity":false,"campuses":["Birla Campus, Srinagar (Garhwal)"],"courseIds":["bsc_cs"],"semesters":[3],"sections":["A"]}','HNBGU_AUTO');
ALTER TABLE public.notices ENABLE TRIGGER USER;
SET LOCAL ROLE authenticated;
SELECT set_config('request.jwt.claim.sub','f9100000-0000-4000-8000-000000000001',true),set_config('request.jwt.claim.role','authenticated',true);
DO $$
DECLARE m jsonb; b jsonb; ref jsonb; expected text; p record;
BEGIN
 m:=public.campusone_notice_manifest_v3('hnbgu_bsc_cs_sem3_secA');
 b:=public.campusone_notice_manifest_v2('hnbgu_bsc_cs_sem3_secA');
 IF m->>'m' IS DISTINCT FROM b->>'m' OR jsonb_array_length(m->'rows')<>jsonb_array_length(b->'rows') THEN RAISE EXCEPTION 'v3 changed authoritative membership'; END IF;
 SELECT item INTO ref FROM jsonb_array_elements(m->'rows') item WHERE item->>'edge_id'='p10_edge_public';
 IF ref IS NULL THEN RAISE EXCEPTION 'public edge reference absent'; END IF;
 IF EXISTS(SELECT 1 FROM jsonb_array_elements(m->'rows') item WHERE item->>'edge_id'='p10_edge_private') THEN RAISE EXCEPTION 'private edge reference'; END IF;
 SELECT * INTO p FROM public.campusone_public_notices() WHERE id='p10_edge_public';
 expected:=(ref->>'head')||to_json(p.title)::text||',"body":'||to_json(p.body)::text||(ref->>'tail');
 IF encode(sha256(convert_to(expected,'UTF8')),'hex')<>ref->>'k' THEN RAISE EXCEPTION 'hydrated digest mismatch'; END IF;
 IF public.campusone_notice_manifest_v3('hnbgu_bsc_cs_sem3_secA','{}',m->>'m')->>'unchanged'<>'true' THEN RAISE EXCEPTION 'warm fast path failed'; END IF;
 IF public.campusone_calendar_edge_manifest()->>'m' IS NULL THEN RAISE EXCEPTION 'missing calendar manifest'; END IF;
END $$;
RESET ROLE;
ROLLBACK;
