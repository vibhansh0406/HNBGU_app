-- Seed the verified university-wide academic calendar from the HNBGU Admission Prospectus 2026-27.
-- Programme/department examination dates are ingested separately from official date-sheet PDFs.
with events(event_date,title,description,event_type) as (
 values
 ('2026-07-13'::date,'Commencement of Academic Session 2026–27','University-wide academic session commencement as listed in the HNBGU Admission Prospectus 2026–27.','ACADEMIC_ACTIVITY'),
 ('2026-07-16'::date,'Odd Semester begins','Odd semester period for all UG, PG, professional and vocational programmes.','ACADEMIC_ACTIVITY'),
 ('2026-09-01'::date,'Odd Semester examination forms open','Examination form submission window opens for all programmes.','DEADLINE'),
 ('2026-09-30'::date,'Odd Semester examination form deadline','Published closing date for odd semester examination form submission.','DEADLINE'),
 ('2026-08-12'::date,'Anti-Ragging Day','University academic calendar observance.','ACADEMIC_ACTIVITY'),
 ('2026-12-01'::date,'HNBGU Foundation Day','University Foundation Day celebration.','ACADEMIC_ACTIVITY'),
 ('2026-12-31'::date,'Odd Semester ends','Published end of the odd semester period, including examinations.','ACADEMIC_ACTIVITY'),
 ('2027-01-01'::date,'Winter Break begins','University-wide winter break begins.','HOLIDAY'),
 ('2027-01-16'::date,'Winter Break ends','University-wide winter break ends.','HOLIDAY'),
 ('2027-01-17'::date,'Even Semester begins','Even semester period for all UG, PG, professional and vocational programmes.','ACADEMIC_ACTIVITY'),
 ('2027-03-01'::date,'Even Semester examination forms open','Examination form submission window opens for all programmes.','DEADLINE'),
 ('2027-03-31'::date,'Even Semester examination form deadline','Published closing date for even semester examination form submission.','DEADLINE'),
 ('2027-04-25'::date,'HNBGU Birth Anniversary','Birth anniversary celebration of Late Shri Hemwati Nandan Bahuguna.','ACADEMIC_ACTIVITY'),
 ('2027-06-01'::date,'Even Semester ends','Published end of the even semester period, including examinations.','ACADEMIC_ACTIVITY'),
 ('2027-06-02'::date,'Summer Break begins','University-wide summer break begins.','HOLIDAY'),
 ('2027-07-14'::date,'Summer Break ends','University-wide summer break ends.','HOLIDAY')
),
source as (
 select
 'https://hnbgu.ac.in/sites/default/files/2026-06/HNB%20pros%2026-27.pdf#page=12'::text as url,
 'https://hnbgu.ac.in/admission-prospectus'::text as page_url,
 'hnbgu-admission-prospectus-2026-27-academic-calendar'::text as doc_key
)
insert into public.academic_calendar_events(
 source_key,source_document_key,title,description,event_date,event_type,audience,
 course_code,course_name,semester,source_url,source_page_url,source_hash,confidence,is_official,created_at,updated_at
)
select md5(source.doc_key||'|'||events.event_date::text||'|'||events.title),
 source.doc_key,events.title,events.description,events.event_date,events.event_type,
 '{"isEntireUniversity":true}'::jsonb,'','HNBGU',null,source.url,source.page_url,
 md5(source.url),0.99,true,
 floor(extract(epoch from now())*1000)::bigint,
 floor(extract(epoch from now())*1000)::bigint
from events cross join source
on conflict (source_key) do update set
 title=excluded.title,description=excluded.description,event_date=excluded.event_date,
 event_type=excluded.event_type,audience=excluded.audience,source_url=excluded.source_url,
 source_page_url=excluded.source_page_url,source_hash=excluded.source_hash,
 confidence=excluded.confidence,is_official=true,
 updated_at=floor(extract(epoch from now())*1000)::bigint;
