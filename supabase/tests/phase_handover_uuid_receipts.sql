-- Regression: production uses UUID, not text, on legacy receipts.
BEGIN;
INSERT INTO public.notice_reads (notice_id, user_id)
VALUES ('00000000-0000-0000-0000-000000000010', '00000000-0000-0000-0000-000000000011');
DO $$ BEGIN
  IF NOT EXISTS (SELECT 1 FROM public.notice_reads_buckets
    WHERE user_id = '00000000-0000-0000-0000-000000000011'
    AND bucket_id = public.campusone_notice_bucket('00000000-0000-0000-0000-000000000010')
    AND '00000000-0000-0000-0000-000000000010' = ANY(read_ids))
  THEN RAISE EXCEPTION 'UUID legacy insert did not mirror'; END IF;
END $$;
DELETE FROM public.notice_reads WHERE notice_id = '00000000-0000-0000-0000-000000000010' AND user_id = '00000000-0000-0000-0000-000000000011';
DO $$ BEGIN
  IF EXISTS (SELECT 1 FROM public.notice_reads_buckets WHERE user_id = '00000000-0000-0000-0000-000000000011'
    AND '00000000-0000-0000-0000-000000000010' = ANY(read_ids))
  THEN RAISE EXCEPTION 'UUID legacy delete did not mirror'; END IF;
END $$;
ROLLBACK;
