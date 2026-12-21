-- Match the actual student-scoped ordered read paths in SupabaseSyncRepository.
-- No RLS or grants change; these indexes only improve access paths.
create index if not exists assignments_section_due_idx
  on public.assignments(section_key, due_date_epoch_millis);
create index if not exists exams_section_date_idx
  on public.exams(section_key, exam_date_epoch_millis);
create index if not exists syllabus_section_subject_unit_idx
  on public.syllabus_topics(section_key, subject_name, unit_number);
