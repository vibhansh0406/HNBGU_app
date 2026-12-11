-- Attendance v2 backend: add the missing user/date index on attendance_logs.
-- Idempotent. No data backfills, no id rewrites, no slot_id column, no trigger.
create index if not exists attendance_logs_user_idx
  on public.attendance_logs (user_id, date_iso desc);

notify pgrst, 'reload schema';
