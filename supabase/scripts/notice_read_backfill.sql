-- Staging/admin only. Run before enabling COMPACT_SYNC_ENABLED, in an
-- approved maintenance window. Keep legacy receipts; never drop them.
-- Snapshot legacy writes and preserve any compact-only receipts. This is a
-- one-way bootstrap, NOT proof of ongoing old/new-client write parity.
BEGIN;
SET LOCAL lock_timeout = '5s';
SET LOCAL statement_timeout = '120s';
LOCK TABLE public.notice_reads IN SHARE MODE;
WITH grouped AS (
  SELECT user_id, public.campusone_notice_bucket(notice_id::text) AS bucket_id,
         array_agg(DISTINCT notice_id::text ORDER BY notice_id::text) AS read_ids
  FROM public.notice_reads
  GROUP BY user_id, public.campusone_notice_bucket(notice_id::text)
)
INSERT INTO public.notice_reads_buckets (user_id, bucket_id, read_ids, updated_at)
SELECT user_id, bucket_id, read_ids, (extract(epoch FROM now()) * 1000)::bigint
FROM grouped
ON CONFLICT (user_id, bucket_id) DO UPDATE SET
  read_ids = (SELECT array_agg(DISTINCT id ORDER BY id)
              FROM unnest(notice_reads_buckets.read_ids || EXCLUDED.read_ids) AS id),
  updated_at = EXCLUDED.updated_at;
DO $$ BEGIN
  IF EXISTS (
    SELECT user_id, notice_id::text FROM public.notice_reads
    EXCEPT
    SELECT user_id, unnest(read_ids) FROM public.notice_reads_buckets
  ) THEN RAISE EXCEPTION 'Missing legacy notice receipts; rollback backfill'; END IF;
END $$;
COMMIT;
