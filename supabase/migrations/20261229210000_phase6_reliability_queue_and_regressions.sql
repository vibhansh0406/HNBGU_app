-- ============================================================================
-- CampusOne Phase 6 — Autonomous Backend Reliability, Queue Engineering,
-- Distributed Scheduler Leases, Terminus Telemetry & Phase 5 Regression Fixes
-- Additive & non-destructive. Safe for mixed legacy + modern clients.
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 1. Phase 5 Regression Fixes
-- ----------------------------------------------------------------------------

-- 1A. Safe bitwise hash bucket helper: works on ALL 2^32 signed int4 values
-- including INT_MIN (-2147483648), where abs(hashtext(x)) throws overflow.
CREATE OR REPLACE FUNCTION public.campusone_notice_bucket(p_notice_id text)
RETURNS smallint
LANGUAGE sql
IMMUTABLE
STRICT
SET search_path = pg_catalog, public
AS $$
  SELECT (hashtext(trim(p_notice_id)) & 63)::smallint;
$$;

-- Upgrade notice read/unread RPCs to use safe bitwise bucket + bounded pagination
CREATE OR REPLACE FUNCTION public.campusone_mark_notices_read(p_notice_ids text[])
RETURNS integer
LANGUAGE plpgsql
SECURITY INVOKER
SET search_path = pg_catalog, public
AS $$
DECLARE
  v_uid uuid := auth.uid();
  v_now bigint := (extract(epoch from now()) * 1000)::bigint;
  v_total int := 0;
BEGIN
  IF v_uid IS NULL THEN
    RAISE EXCEPTION 'Authentication required' USING ERRCODE = '28000';
  END IF;

  WITH cleaned AS (
    SELECT DISTINCT trim(id) AS nid, public.campusone_notice_bucket(id) AS b
    FROM unnest(coalesce(p_notice_ids, '{}'::text[])) AS id
    WHERE trim(id) <> ''
  ), grouped AS (
    SELECT b, array_agg(nid ORDER BY nid) AS ids
    FROM cleaned
    GROUP BY b
  ), upserted AS (
    INSERT INTO public.notice_reads_buckets (user_id, bucket_id, read_ids, updated_at)
    SELECT v_uid, b, ids, v_now FROM grouped
    ON CONFLICT (user_id, bucket_id) DO UPDATE SET
      read_ids = (
        SELECT coalesce(array_agg(DISTINCT x ORDER BY x), '{}'::text[])
        FROM unnest(notice_reads_buckets.read_ids || EXCLUDED.read_ids) AS x
      ),
      updated_at = EXCLUDED.updated_at
    RETURNING bucket_id
  )
  SELECT coalesce(sum(coalesce(array_length(read_ids, 1), 0)), 0)::int
    INTO v_total
  FROM public.notice_reads_buckets
  WHERE user_id = v_uid;

  RETURN v_total;
END $$;

CREATE OR REPLACE FUNCTION public.campusone_unmark_notice_read(p_notice_id text)
RETURNS integer
LANGUAGE plpgsql
SECURITY INVOKER
SET search_path = pg_catalog, public
AS $$
DECLARE
  v_uid uuid := auth.uid();
  v_clean text := trim(coalesce(p_notice_id, ''));
  v_bucket smallint;
  v_count int := 0;
BEGIN
  IF v_uid IS NULL THEN
    RAISE EXCEPTION 'Authentication required' USING ERRCODE = '28000';
  END IF;
  IF v_clean = '' THEN RETURN 0; END IF;
  v_bucket := public.campusone_notice_bucket(v_clean);

  UPDATE public.notice_reads_buckets
  SET read_ids = array_remove(read_ids, v_clean),
      updated_at = (extract(epoch from now()) * 1000)::bigint
  WHERE user_id = v_uid AND bucket_id = v_bucket;

  -- Also clear any legacy notice_reads row so older app versions stay consistent
  -- (trigger uses pg_trigger_depth() < 1 so no recursion occurs).
  DELETE FROM public.notice_reads
  WHERE user_id = v_uid AND notice_id::text = v_clean;

  SELECT coalesce(sum(coalesce(array_length(read_ids, 1), 0)), 0)::int
    INTO v_count
  FROM public.notice_reads_buckets
  WHERE user_id = v_uid;

  RETURN v_count;
END $$;

-- Bounded paginated + delta fetch RPC (prevents 1.35 MB responses at 50k reads/user)
-- Drop 1-arg signature cleanly if replaced by defaulted 3-arg signature
DROP FUNCTION IF EXISTS public.campusone_get_read_notices(bigint);
CREATE OR REPLACE FUNCTION public.campusone_get_read_notices(
  p_since_ms bigint DEFAULT 0,
  p_bucket_from smallint DEFAULT 0,
  p_bucket_limit smallint DEFAULT 64
) RETURNS jsonb
LANGUAGE sql
STABLE
SECURITY INVOKER
SET search_path = pg_catalog, public
AS $$
  WITH bounded AS (
    SELECT bucket_id, read_ids, updated_at
    FROM public.notice_reads_buckets
    WHERE user_id = auth.uid()
      AND bucket_id >= greatest(0, coalesce(p_bucket_from, 0))
      AND bucket_id < least(64, greatest(0, coalesce(p_bucket_from, 0)) + least(64, greatest(1, coalesce(p_bucket_limit, 64))))
      AND (coalesce(p_since_ms, 0) <= 0 OR updated_at > p_since_ms)
    ORDER BY bucket_id
  )
  SELECT jsonb_build_object(
    'server_time', (extract(epoch from now()) * 1000)::bigint,
    'incremental', (coalesce(p_since_ms, 0) > 0),
    'bucket_from', greatest(0, coalesce(p_bucket_from, 0)),
    'next_bucket', CASE
      WHEN greatest(0, coalesce(p_bucket_from, 0)) + least(64, greatest(1, coalesce(p_bucket_limit, 64))) < 64
      THEN greatest(0, coalesce(p_bucket_from, 0)) + least(64, greatest(1, coalesce(p_bucket_limit, 64)))
      ELSE NULL
    END,
    'buckets', coalesce((
      SELECT jsonb_agg(jsonb_build_object(
        'bucket_id', bucket_id,
        'read_ids', read_ids,
        'updated_at', updated_at
      ) ORDER BY bucket_id)
      FROM bounded
    ), '[]'::jsonb)
  );
$$;

REVOKE ALL ON FUNCTION public.campusone_get_read_notices(bigint, smallint, smallint) FROM public, anon;
GRANT EXECUTE ON FUNCTION public.campusone_get_read_notices(bigint, smallint, smallint) TO authenticated;

-- 1B. Hardened legacy notice_reads mirror trigger (bitwise bucket + depth guard)
CREATE OR REPLACE FUNCTION public.campusone_trg_mirror_notice_read()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, public
AS $$
DECLARE
  v_uid uuid;
  v_bucket smallint;
  v_now bigint := (extract(epoch from now()) * 1000)::bigint;
BEGIN
  IF current_setting('campusone.skip_legacy_mirror', true) = '1' THEN
    RETURN coalesce(NEW, OLD);
  END IF;

  IF TG_OP = 'DELETE' THEN
    IF OLD.user_id::text !~ '^[0-9a-fA-F-]{36}$' THEN RETURN OLD; END IF;
    v_uid := OLD.user_id::uuid;
    v_bucket := public.campusone_notice_bucket(OLD.notice_id::text);
    UPDATE public.notice_reads_buckets
    SET read_ids = array_remove(read_ids, trim(OLD.notice_id::text)),
        updated_at = v_now
    WHERE user_id = v_uid AND bucket_id = v_bucket;
    RETURN OLD;
  END IF;

  IF NEW.user_id::text !~ '^[0-9a-fA-F-]{36}$' THEN RETURN NEW; END IF;
  v_uid := NEW.user_id::uuid;
  v_bucket := public.campusone_notice_bucket(NEW.notice_id::text);
  INSERT INTO public.notice_reads_buckets (user_id, bucket_id, read_ids, updated_at)
  VALUES (v_uid, v_bucket, ARRAY[trim(NEW.notice_id::text)], v_now)
  ON CONFLICT (user_id, bucket_id) DO UPDATE SET
    read_ids = CASE WHEN trim(NEW.notice_id::text) = ANY(notice_reads_buckets.read_ids)
                    THEN notice_reads_buckets.read_ids
                    ELSE array_append(notice_reads_buckets.read_ids, trim(NEW.notice_id::text)) END,
    updated_at = EXCLUDED.updated_at;
  RETURN NEW;
END $$;

DROP TRIGGER IF EXISTS trg_notice_reads_mirror_to_buckets ON public.notice_reads;
CREATE TRIGGER trg_notice_reads_mirror_to_buckets
  AFTER INSERT OR DELETE ON public.notice_reads
  FOR EACH ROW
  WHEN (pg_trigger_depth() < 1)
  EXECUTE FUNCTION public.campusone_trg_mirror_notice_read();

-- 1C. Hardened attendance session upsert (eliminates duplicate journal entries on identical re-upserts)
CREATE OR REPLACE FUNCTION public.campusone_upsert_attendance_session_internal(
  p_uid uuid,
  p_subject_id text,
  p_sem_key smallint,
  p_date_iso text,
  p_slot_id text,
  p_new_state smallint,
  p_note text DEFAULT ''
) RETURNS jsonb
LANGUAGE plpgsql
SECURITY INVOKER
SET search_path = pg_catalog, public
AS $$
DECLARE
  v_subject_idx smallint;
  v_slots bytea;
  v_offsets smallint[];
  v_keys text[];
  v_base_day int;
  v_epoch_day int;
  v_day_offset smallint;
  v_present int;
  v_total int;
  v_ver int;
  v_slot_idx int := -1;
  v_i int;
  v_byte_idx int;
  v_shift int;
  v_mask int;
  v_cur_byte int;
  v_old_state int;
  v_new_byte int;
  v_need_bytes int;
  v_clean_slot text := coalesce(nullif(trim(p_slot_id), ''), 'default');
  v_clean_note text := left(coalesce(p_note, ''), 240);
  v_last_note text := '';
BEGIN
  IF p_new_state < 0 OR p_new_state > 3 THEN
    RAISE EXCEPTION 'new_state must be 0..3' USING ERRCODE = '22023';
  END IF;

  SELECT subject_idx INTO v_subject_idx
  FROM public.attendance_subject_map
  WHERE user_id = p_uid AND subject_id = p_subject_id;

  IF NOT FOUND THEN
    PERFORM pg_advisory_xact_lock(hashtext('att_subj_' || p_uid::text));
    SELECT subject_idx INTO v_subject_idx
    FROM public.attendance_subject_map
    WHERE user_id = p_uid AND subject_id = p_subject_id;
    IF NOT FOUND THEN
      SELECT coalesce(max(subject_idx) + 1, 0)::smallint INTO v_subject_idx
      FROM public.attendance_subject_map
      WHERE user_id = p_uid;
      INSERT INTO public.attendance_subject_map (user_id, subject_id, subject_idx)
      VALUES (p_uid, p_subject_id, v_subject_idx)
      ON CONFLICT (user_id, subject_id) DO NOTHING;
      SELECT subject_idx INTO v_subject_idx
      FROM public.attendance_subject_map
      WHERE user_id = p_uid AND subject_id = p_subject_id;
    END IF;
  END IF;

  v_epoch_day := (p_date_iso::date - DATE '1970-01-01');

  SELECT slots, base_epoch_day, slot_day_offsets, slot_keys, present_cnt, total_cnt, version
    INTO v_slots, v_base_day, v_offsets, v_keys, v_present, v_total, v_ver
  FROM public.attendance_bitmaps
  WHERE user_id = p_uid AND subject_idx = v_subject_idx AND sem_key = p_sem_key
  FOR UPDATE;

  IF NOT FOUND THEN
    v_slots := decode(repeat('00', 32), 'hex');
    v_base_day := 20454;
    v_offsets := '{}'::smallint[];
    v_keys := '{}'::text[];
    v_present := 0; v_total := 0; v_ver := 0;
  END IF;

  v_day_offset := (v_epoch_day - v_base_day)::smallint;

  FOR v_i IN 1..coalesce(array_length(v_offsets, 1), 0) LOOP
    IF v_offsets[v_i] = v_day_offset AND v_keys[v_i] = v_clean_slot THEN
      v_slot_idx := v_i - 1;
      EXIT;
    END IF;
  END LOOP;

  IF v_slot_idx = -1 THEN
    v_slot_idx := coalesce(array_length(v_offsets, 1), 0);
    IF v_slot_idx >= 1024 THEN
      RAISE EXCEPTION 'Maximum 1024 sessions per subject/semester reached' USING ERRCODE = '22023';
    END IF;
    v_offsets := array_append(v_offsets, v_day_offset);
    v_keys := array_append(v_keys, v_clean_slot);
  END IF;

  v_byte_idx := v_slot_idx / 4;
  v_shift := (v_slot_idx % 4) * 2;
  v_mask := ~(3 << v_shift) & 255;

  IF v_byte_idx >= octet_length(v_slots) THEN
    v_need_bytes := (((v_byte_idx / 32) + 1) * 32);
    v_slots := v_slots || decode(repeat('00', v_need_bytes - octet_length(v_slots)), 'hex');
  END IF;

  v_cur_byte := get_byte(v_slots, v_byte_idx);
  v_old_state := (v_cur_byte >> v_shift) & 3;

  -- Check latest journal note so re-upserting an identical legacy row never duplicates journal entries
  IF v_old_state = p_new_state THEN
    IF v_clean_note = '' THEN
      RETURN jsonb_build_object(
        'subject_idx', v_subject_idx, 'slot_idx', v_slot_idx,
        'version', v_ver, 'present_cnt', v_present, 'total_cnt', v_total, 'changed', false
      );
    END IF;
    SELECT coalesce(note, '') INTO v_last_note
    FROM public.attendance_journal
    WHERE user_id = p_uid AND subject_idx = v_subject_idx AND sem_key = p_sem_key AND slot_idx = v_slot_idx::smallint
    ORDER BY id DESC LIMIT 1;
    IF v_last_note = v_clean_note THEN
      RETURN jsonb_build_object(
        'subject_idx', v_subject_idx, 'slot_idx', v_slot_idx,
        'version', v_ver, 'present_cnt', v_present, 'total_cnt', v_total, 'changed', false
      );
    END IF;
  END IF;

  v_new_byte := (v_cur_byte & v_mask) | ((p_new_state & 3) << v_shift);
  v_slots := set_byte(v_slots, v_byte_idx, v_new_byte);

  IF v_old_state IN (1, 2) THEN v_total := v_total - 1; END IF;
  IF v_old_state = 2 THEN v_present := v_present - 1; END IF;
  IF p_new_state IN (1, 2) THEN v_total := v_total + 1; END IF;
  IF p_new_state = 2 THEN v_present := v_present + 1; END IF;

  INSERT INTO public.attendance_bitmaps (
    user_id, subject_idx, sem_key, slots, base_epoch_day, slot_day_offsets, slot_keys,
    present_cnt, total_cnt, version, updated_at
  )
  VALUES (
    p_uid, v_subject_idx, p_sem_key, v_slots, v_base_day, v_offsets, v_keys,
    v_present, v_total, v_ver + 1, (extract(epoch from now()) * 1000)::bigint
  )
  ON CONFLICT (user_id, subject_idx, sem_key)
  DO UPDATE SET
    slots = EXCLUDED.slots,
    slot_day_offsets = EXCLUDED.slot_day_offsets,
    slot_keys = EXCLUDED.slot_keys,
    present_cnt = EXCLUDED.present_cnt,
    total_cnt = EXCLUDED.total_cnt,
    version = EXCLUDED.version,
    updated_at = EXCLUDED.updated_at;

  IF v_old_state <> 0 OR v_clean_note <> '' THEN
    INSERT INTO public.attendance_journal (user_id, subject_idx, sem_key, slot_idx, prev_state, new_state, note)
    VALUES (p_uid, v_subject_idx, p_sem_key, v_slot_idx::smallint, v_old_state::smallint, p_new_state, v_clean_note);
  END IF;

  RETURN jsonb_build_object(
    'subject_idx', v_subject_idx, 'slot_idx', v_slot_idx,
    'version', v_ver + 1, 'present_cnt', v_present, 'total_cnt', v_total, 'changed', true
  );
END $$;

DROP TRIGGER IF EXISTS trg_attendance_logs_mirror_to_binary ON public.attendance_logs;
CREATE TRIGGER trg_attendance_logs_mirror_to_binary
  AFTER INSERT OR UPDATE OR DELETE ON public.attendance_logs
  FOR EACH ROW
  WHEN (pg_trigger_depth() < 1)
  EXECUTE FUNCTION public.campusone_trg_mirror_attendance_log();

-- ----------------------------------------------------------------------------
-- 2. Reliable Priority-Aware Transactional Notification Outbox
-- ----------------------------------------------------------------------------
ALTER TABLE public.hnbgu_notification_outbox
  ADD COLUMN IF NOT EXISTS priority smallint NOT NULL DEFAULT 50,
  ADD COLUMN IF NOT EXISTS dead_lettered_at timestamptz,
  ADD COLUMN IF NOT EXISTS accepted_tokens integer NOT NULL DEFAULT 0,
  ADD COLUMN IF NOT EXISTS failed_tokens integer NOT NULL DEFAULT 0,
  ADD COLUMN IF NOT EXISTS invalid_tokens_cleaned integer NOT NULL DEFAULT 0;

CREATE INDEX IF NOT EXISTS hnbgu_notification_outbox_priority_due_idx
  ON public.hnbgu_notification_outbox (priority ASC, next_attempt_at ASC, created_at ASC)
  WHERE status = 'PENDING';

-- Atomic idempotent enqueue helper (used alongside notice publication)
CREATE OR REPLACE FUNCTION public.campusone_enqueue_notice_outbox(
  p_id text,
  p_payload jsonb,
  p_priority smallint DEFAULT 50
) RETURNS boolean
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, public
AS $$
BEGIN
  INSERT INTO public.hnbgu_notification_outbox (id, payload, priority, status, next_attempt_at)
  VALUES (trim(p_id), coalesce(p_payload, '{}'::jsonb), least(100, greatest(1, coalesce(p_priority, 50))), 'PENDING', now())
  ON CONFLICT (id) DO NOTHING;
  RETURN FOUND;
END $$;

REVOKE ALL ON FUNCTION public.campusone_enqueue_notice_outbox(text, jsonb, smallint) FROM public, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.campusone_enqueue_notice_outbox(text, jsonb, smallint) TO service_role;

-- Upgrade monitor_claim_push: priority ordering, backpressure, stuck-lease recovery, dead-lettering
CREATE OR REPLACE FUNCTION public.monitor_claim_push()
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  r public.hnbgu_notification_outbox%rowtype;
  v_active_leases int;
BEGIN
  IF NOT EXISTS (SELECT 1 FROM public.monitor_controls WHERE NOT paused FOR SHARE) THEN
    RETURN NULL;
  END IF;

  -- Backpressure guard: bound concurrent in-flight push leases to protect student DB traffic
  SELECT count(*) INTO v_active_leases
  FROM public.hnbgu_notification_outbox
  WHERE status = 'PENDING' AND lease_until > now();
  IF v_active_leases >= 10 THEN
    RETURN NULL;
  END IF;

  -- Prune stale receipts safely (>7d and not referenced by any pending job)
  DELETE FROM public.monitor_push_receipts t
  WHERE t.accepted_at < now() - interval '7 days'
    AND NOT EXISTS (
      SELECT 1 FROM public.hnbgu_notification_outbox q
      WHERE q.payload->>'dedupe_key' = t.digest_key AND q.status = 'PENDING'
    );

  -- Dead-letter exhausted or expired jobs (>48h or >=10 attempts)
  UPDATE public.hnbgu_notification_outbox
  SET status = 'FAILED',
      lease_id = NULL,
      lease_until = NULL,
      dead_lettered_at = coalesce(dead_lettered_at, now()),
      last_error = CASE WHEN coalesce(last_error, '') = '' THEN 'Retry window expired' ELSE last_error END,
      updated_at = (extract(epoch from now()) * 1000)::bigint
  WHERE status = 'PENDING'
    AND (attempts >= 10 OR created_at < extract(epoch from now() - interval '48 hours') * 1000)
    AND (lease_until IS NULL OR lease_until <= now());

  -- Priority-ordered SKIP LOCKED claim (also automatically reclaims crashed/expired leases)
  SELECT * INTO r
  FROM public.hnbgu_notification_outbox
  WHERE status = 'PENDING'
    AND attempts < 10
    AND next_attempt_at <= now()
    AND (lease_until IS NULL OR lease_until <= now())
  ORDER BY priority ASC, created_at ASC, id ASC
  LIMIT 1
  FOR UPDATE SKIP LOCKED;

  IF NOT FOUND THEN RETURN NULL; END IF;

  UPDATE public.hnbgu_notification_outbox
  SET lease_id = gen_random_uuid(),
      lease_until = now() + interval '10 minutes',
      attempts = attempts + 1,
      updated_at = (extract(epoch from now()) * 1000)::bigint
  WHERE id = r.id
  RETURNING * INTO r;

  RETURN jsonb_build_object(
    'id', r.id,
    'payload', r.payload,
    'lease_id', r.lease_id,
    'priority', r.priority,
    'attempts', r.attempts
  );
END $$;

-- Upgrade monitor_finish_push: jittered exponential backoff + delivery telemetry
DROP FUNCTION IF EXISTS public.monitor_finish_push(text, uuid, text, text);
CREATE OR REPLACE FUNCTION public.monitor_finish_push(
  p_id text,
  p_lease uuid,
  p_outcome text,
  p_error text,
  p_accepted integer DEFAULT 0,
  p_failed integer DEFAULT 0,
  p_cleaned integer DEFAULT 0
) RETURNS boolean
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_jitter_sec integer := floor(random() * 30)::integer;
BEGIN
  IF p_outcome IS NULL OR p_outcome NOT IN ('FCM_ACCEPTED', 'INBOX_ONLY', 'RETRY') THEN
    RAISE EXCEPTION 'Invalid outcome';
  END IF;

  UPDATE public.hnbgu_notification_outbox
  SET status = CASE
        WHEN p_outcome <> 'RETRY' THEN 'SENT'
        WHEN attempts >= 10 THEN 'FAILED'
        ELSE 'PENDING'
      END,
      delivery_outcome = CASE WHEN p_outcome = 'RETRY' THEN '' ELSE p_outcome END,
      last_error = CASE WHEN p_outcome = 'RETRY' THEN left(coalesce(p_error, ''), 500) ELSE '' END,
      sent_at = CASE WHEN p_outcome <> 'RETRY' THEN (extract(epoch from now()) * 1000)::bigint ELSE sent_at END,
      dead_lettered_at = CASE WHEN p_outcome = 'RETRY' AND attempts >= 10 THEN now() ELSE dead_lettered_at END,
      accepted_tokens = greatest(0, coalesce(p_accepted, 0)),
      failed_tokens = greatest(0, coalesce(p_failed, 0)),
      invalid_tokens_cleaned = greatest(0, coalesce(p_cleaned, 0)),
      next_attempt_at = now() + make_interval(secs => (60 * (2 ^ least(attempts, 8))::integer) + v_jitter_sec),
      lease_id = NULL,
      lease_until = NULL,
      updated_at = (extract(epoch from now()) * 1000)::bigint
  WHERE id = p_id AND lease_id = p_lease AND status = 'PENDING' AND lease_until > now();

  RETURN FOUND;
END $$;

REVOKE ALL ON FUNCTION public.monitor_finish_push(text, uuid, text, text, integer, integer, integer) FROM public, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.monitor_finish_push(text, uuid, text, text, integer, integer, integer) TO service_role;

-- ----------------------------------------------------------------------------
-- 3. Durable Notice Processing Lifecycle State Machine
-- DISCOVERED -> FETCHED -> VERIFIED -> CLASSIFIED -> REVIEW_REQUIRED|APPROVED
--            -> PUBLISHED -> NOTIFICATION_QUEUED -> DELIVERY_PROCESSED
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.hnbgu_notice_pipeline (
  id text PRIMARY KEY,
  source_key text NOT NULL,
  source_url text NOT NULL,
  content_sha256 text NOT NULL,
  revision_no integer NOT NULL DEFAULT 1,
  stage text NOT NULL DEFAULT 'DISCOVERED' CHECK (stage IN (
    'DISCOVERED', 'FETCHED', 'VERIFIED', 'CLASSIFIED',
    'REVIEW_REQUIRED', 'APPROVED', 'PUBLISHED',
    'NOTIFICATION_QUEUED', 'DELIVERY_PROCESSED', 'DUPLICATE', 'REJECTED'
  )),
  confidence double precision,
  audience jsonb NOT NULL DEFAULT '{}'::jsonb,
  notice_id text,
  outbox_id text,
  last_error text NOT NULL DEFAULT '',
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE (source_key, content_sha256)
);

CREATE INDEX IF NOT EXISTS hnbgu_notice_pipeline_stage_idx
  ON public.hnbgu_notice_pipeline (stage, updated_at DESC);

ALTER TABLE public.hnbgu_notice_pipeline ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON TABLE public.hnbgu_notice_pipeline FROM public, anon, authenticated;
GRANT ALL ON TABLE public.hnbgu_notice_pipeline TO service_role;

-- Idempotent pipeline upsert + revision bump on notice correction
CREATE OR REPLACE FUNCTION public.campusone_pipeline_advance(
  p_source_key text,
  p_source_url text,
  p_content_sha256 text,
  p_stage text,
  p_confidence double precision DEFAULT NULL,
  p_audience jsonb DEFAULT '{}'::jsonb,
  p_notice_id text DEFAULT NULL,
  p_outbox_id text DEFAULT NULL,
  p_error text DEFAULT ''
) RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, public
AS $$
DECLARE
  v_existing public.hnbgu_notice_pipeline%rowtype;
  v_rev integer;
  v_id text;
  v_effective_stage text := p_stage;
BEGIN
  -- Exact duplicate check by (source_key, content_sha256)
  SELECT * INTO v_existing
  FROM public.hnbgu_notice_pipeline
  WHERE source_key = p_source_key AND content_sha256 = p_content_sha256;

  IF FOUND THEN
    -- Never downgrade an already-published or delivered notice
    IF v_existing.stage IN ('PUBLISHED', 'NOTIFICATION_QUEUED', 'DELIVERY_PROCESSED')
       AND p_stage IN ('DISCOVERED', 'FETCHED', 'VERIFIED', 'CLASSIFIED') THEN
      RETURN jsonb_build_object('id', v_existing.id, 'stage', v_existing.stage, 'duplicate', true, 'revision_no', v_existing.revision_no);
    END IF;
    UPDATE public.hnbgu_notice_pipeline
    SET stage = v_effective_stage,
        confidence = coalesce(p_confidence, confidence),
        audience = CASE WHEN p_audience IS NOT NULL AND p_audience <> '{}'::jsonb THEN p_audience ELSE audience END,
        notice_id = coalesce(p_notice_id, notice_id),
        outbox_id = coalesce(p_outbox_id, outbox_id),
        last_error = left(coalesce(p_error, ''), 500),
        updated_at = now()
    WHERE id = v_existing.id
    RETURNING * INTO v_existing;
    RETURN jsonb_build_object('id', v_existing.id, 'stage', v_existing.stage, 'duplicate', false, 'revision_no', v_existing.revision_no);
  END IF;

  -- Detect correction/revision: same source_key with a new content hash
  SELECT coalesce(max(revision_no), 0) + 1 INTO v_rev
  FROM public.hnbgu_notice_pipeline
  WHERE source_key = p_source_key;

  -- Enforce confidence gate: uncertain classifications route to REVIEW_REQUIRED
  IF v_effective_stage = 'CLASSIFIED' AND coalesce(p_confidence, 0.0) < 0.75 THEN
    v_effective_stage := 'REVIEW_REQUIRED';
  END IF;

  v_id := md5(p_source_key || ':' || p_content_sha256);
  INSERT INTO public.hnbgu_notice_pipeline (
    id, source_key, source_url, content_sha256, revision_no, stage,
    confidence, audience, notice_id, outbox_id, last_error
  )
  VALUES (
    v_id, p_source_key, p_source_url, p_content_sha256, v_rev, v_effective_stage,
    p_confidence, coalesce(p_audience, '{}'::jsonb), p_notice_id, p_outbox_id, left(coalesce(p_error, ''), 500)
  );

  RETURN jsonb_build_object('id', v_id, 'stage', v_effective_stage, 'duplicate', false, 'revision_no', v_rev);
END $$;

REVOKE ALL ON FUNCTION public.campusone_pipeline_advance(text, text, text, text, double precision, jsonb, text, text, text) FROM public, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.campusone_pipeline_advance(text, text, text, text, double precision, jsonb, text, text, text) TO service_role;

-- ----------------------------------------------------------------------------
-- 4. Distributed Scheduler Lease Coordination (Sentinel primary + GH fallback)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.campusone_scheduler_leases (
  job_name text PRIMARY KEY,
  lease_owner text NOT NULL,
  lease_token uuid NOT NULL,
  acquired_at timestamptz NOT NULL DEFAULT now(),
  expires_at timestamptz NOT NULL,
  last_outcome text NOT NULL DEFAULT 'RUNNING',
  consecutive_failures integer NOT NULL DEFAULT 0
);

ALTER TABLE public.campusone_scheduler_leases ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON TABLE public.campusone_scheduler_leases FROM public, anon, authenticated;
GRANT ALL ON TABLE public.campusone_scheduler_leases TO service_role;

CREATE OR REPLACE FUNCTION public.campusone_acquire_scheduler_lease(
  p_job_name text,
  p_owner text,
  p_ttl_sec integer DEFAULT 900
) RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, public
AS $$
DECLARE
  v_token uuid := gen_random_uuid();
  v_now timestamptz := now();
  v_exp timestamptz := v_now + make_interval(secs => least(3600, greatest(30, coalesce(p_ttl_sec, 900))));
  v_row public.campusone_scheduler_leases%rowtype;
BEGIN
  INSERT INTO public.campusone_scheduler_leases (job_name, lease_owner, lease_token, acquired_at, expires_at, last_outcome)
  VALUES (p_job_name, left(p_owner, 80), v_token, v_now, v_exp, 'RUNNING')
  ON CONFLICT (job_name) DO UPDATE SET
    lease_owner = EXCLUDED.lease_owner,
    lease_token = EXCLUDED.lease_token,
    acquired_at = EXCLUDED.acquired_at,
    expires_at = EXCLUDED.expires_at,
    last_outcome = 'RUNNING'
  WHERE public.campusone_scheduler_leases.expires_at <= v_now
  RETURNING * INTO v_row;

  IF NOT FOUND THEN
    SELECT * INTO v_row FROM public.campusone_scheduler_leases WHERE job_name = p_job_name;
    RETURN jsonb_build_object(
      'acquired', false,
      'current_owner', v_row.lease_owner,
      'expires_at', v_row.expires_at
    );
  END IF;

  RETURN jsonb_build_object(
    'acquired', true,
    'lease_token', v_row.lease_token,
    'expires_at', v_row.expires_at
  );
END $$;

CREATE OR REPLACE FUNCTION public.campusone_release_scheduler_lease(
  p_job_name text,
  p_lease_token uuid,
  p_outcome text DEFAULT 'SUCCESS'
) RETURNS boolean
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, public
AS $$
BEGIN
  UPDATE public.campusone_scheduler_leases
  SET expires_at = now(),
      last_outcome = left(coalesce(p_outcome, 'SUCCESS'), 40),
      consecutive_failures = CASE WHEN p_outcome = 'SUCCESS' THEN 0 ELSE consecutive_failures + 1 END
  WHERE job_name = p_job_name AND lease_token = p_lease_token;
  RETURN FOUND;
END $$;

REVOKE ALL ON FUNCTION public.campusone_acquire_scheduler_lease(text, text, integer) FROM public, anon, authenticated;
REVOKE ALL ON FUNCTION public.campusone_release_scheduler_lease(text, uuid, text) FROM public, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.campusone_acquire_scheduler_lease(text, text, integer) TO service_role;
GRANT EXECUTE ON FUNCTION public.campusone_release_scheduler_lease(text, uuid, text) TO service_role;

-- ----------------------------------------------------------------------------
-- 5. Safe Bounded Retention Pruning (never touches academic/attendance/audit logs)
-- ----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION public.campusone_prune_operational_tables()
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, public
AS $$
DECLARE
  v_receipts int := 0;
  v_outbox int := 0;
  v_public_jobs int := 0;
BEGIN
  DELETE FROM public.monitor_push_receipts
  WHERE accepted_at < now() - interval '7 days';
  GET DIAGNOSTICS v_receipts = ROW_COUNT;

  DELETE FROM public.hnbgu_notification_outbox
  WHERE status = 'SENT'
    AND sent_at IS NOT NULL
    AND sent_at < (extract(epoch from now() - interval '30 days') * 1000)::bigint;
  GET DIAGNOSTICS v_outbox = ROW_COUNT;

  DELETE FROM public.public_jobs
  WHERE status IN ('done', 'failed')
    AND updated_at < now() - interval '14 days';
  GET DIAGNOSTICS v_public_jobs = ROW_COUNT;

  RETURN jsonb_build_object(
    'pruned_receipts', v_receipts,
    'pruned_sent_outbox', v_outbox,
    'pruned_public_jobs', v_public_jobs
  );
END $$;

REVOKE ALL ON FUNCTION public.campusone_prune_operational_tables() FROM public, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.campusone_prune_operational_tables() TO service_role;

-- ----------------------------------------------------------------------------
-- 6. Extended Terminus Operational Controls (additive keys, owner-only audited)
-- ----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION public.owner_monitor_delivery_status()
RETURNS jsonb
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $$
BEGIN
  IF NOT coalesce(public.campusone_is_owner(), false) OR NOT EXISTS (
    SELECT 1 FROM public.profiles WHERE id = auth.uid() AND NOT is_suspended
  ) THEN
    RAISE EXCEPTION 'Owner access required' USING ERRCODE = '42501';
  END IF;

  RETURN jsonb_build_object(
    'paused', (SELECT paused FROM public.monitor_controls),
    'drafts_paused', (SELECT drafts_paused FROM public.monitor_controls),
    'pending', (SELECT count(*) FROM public.hnbgu_notification_outbox WHERE status = 'PENDING'),
    'failed', (SELECT count(*) FROM public.hnbgu_notification_outbox WHERE status = 'FAILED'),
    'accepted', (SELECT count(*) FROM public.hnbgu_notification_outbox WHERE delivery_outcome = 'FCM_ACCEPTED'),
    'inbox_only', (SELECT count(*) FROM public.hnbgu_notification_outbox WHERE delivery_outcome = 'INBOX_ONLY'),
    'oldest_pending_age_sec', coalesce((
      SELECT round(((extract(epoch from now()) * 1000)::bigint - min(created_at)) / 1000.0)
      FROM public.hnbgu_notification_outbox WHERE status = 'PENDING'
    ), 0),
    'retry_total', coalesce((
      SELECT sum(greatest(0, attempts - 1))
      FROM public.hnbgu_notification_outbox
      WHERE created_at >= extract(epoch from now() - interval '48 hours') * 1000
    ), 0),
    'dead_letter_count', (
      SELECT count(*) FROM public.hnbgu_notification_outbox
      WHERE status = 'FAILED' AND dead_lettered_at IS NOT NULL
    ),
    'active_leases', (
      SELECT count(*) FROM public.hnbgu_notification_outbox
      WHERE status = 'PENDING' AND lease_until > now()
    ),
    'review_backlog_count', (
      SELECT count(*) FROM public.hnbgu_notice_pipeline WHERE stage = 'REVIEW_REQUIRED'
    ),
    'duplicate_suppressed_count', (
      SELECT count(*) FROM public.hnbgu_notice_pipeline WHERE stage = 'DUPLICATE'
    ),
    'classification_failures', (
      SELECT count(*) FROM public.hnbgu_notice_pipeline
      WHERE stage = 'REJECTED' AND updated_at >= now() - interval '7 days'
    ),
    'last_successful_run_at', (
      SELECT max(started_at) FROM public.hnbgu_monitor_runs WHERE status = 'SUCCESS'
    ),
    'scheduler_leases', coalesce((
      SELECT jsonb_agg(jsonb_build_object(
        'job_name', job_name, 'owner', lease_owner,
        'expires_at', expires_at, 'last_outcome', last_outcome,
        'consecutive_failures', consecutive_failures
      )) FROM public.campusone_scheduler_leases
    ), '[]'::jsonb),
    'failures', coalesce((
      SELECT jsonb_agg(to_jsonb(x)) FROM (
        SELECT id, attempts, priority, left(last_error, 120) AS last_error,
               left(payload->>'title', 120) AS title
        FROM public.hnbgu_notification_outbox
        WHERE status = 'FAILED' AND created_at >= extract(epoch from now() - interval '48 hours') * 1000
        ORDER BY updated_at DESC, id LIMIT 20
      ) x
    ), '[]'::jsonb),
    'drafts', coalesce((
      SELECT jsonb_agg(to_jsonb(x)) FROM (
        SELECT id, subject, source_url, body, provider, model, state,
               source_key = 'OWNER_PDF' AS manual,
               audience->'semesters' AS semesters, audience->'courseIds' AS courses
        FROM public.owner_study_drafts
        WHERE state IN ('REVIEW', 'FAILED')
        ORDER BY state DESC, created_at, id LIMIT 10
      ) x
    ), '[]'::jsonb),
    'waiting', (SELECT count(*) FROM public.owner_study_drafts WHERE state IN ('PENDING', 'GENERATING')),
    'history', coalesce((
      SELECT jsonb_agg(to_jsonb(x)) FROM (
        SELECT action, target, created_at FROM public.monitor_control_log ORDER BY created_at DESC LIMIT 5
      ) x
    ), '[]'::jsonb)
  );
END $$;

CREATE OR REPLACE FUNCTION public.owner_monitor_delivery_action(p_action text, p_id text DEFAULT NULL)
RETURNS boolean
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
BEGIN
  IF NOT coalesce(public.campusone_is_owner(), false) OR NOT EXISTS (
    SELECT 1 FROM public.profiles WHERE id = auth.uid() AND NOT is_suspended
  ) THEN
    RAISE EXCEPTION 'Owner access required' USING ERRCODE = '42501';
  END IF;

  IF p_action IN ('PAUSE', 'RESUME') THEN
    UPDATE public.monitor_controls SET paused = (p_action = 'PAUSE') WHERE paused <> (p_action = 'PAUSE');
  ELSIF p_action IN ('STOP_DRAFTS', 'START_DRAFTS') THEN
    UPDATE public.monitor_controls SET drafts_paused = (p_action = 'STOP_DRAFTS') WHERE drafts_paused <> (p_action = 'STOP_DRAFTS');
  ELSIF p_action = 'RETRY' THEN
    UPDATE public.hnbgu_notification_outbox
    SET status = 'PENDING', attempts = 0, last_error = '', dead_lettered_at = NULL,
        next_attempt_at = now(), lease_id = NULL, lease_until = NULL, delivery_outcome = '',
        updated_at = (extract(epoch from now()) * 1000)::bigint
    WHERE id = p_id AND status = 'FAILED'
      AND created_at >= extract(epoch from now() - interval '48 hours') * 1000;
  ELSIF p_action = 'RETRY_ALL_FAILED' THEN
    UPDATE public.hnbgu_notification_outbox
    SET status = 'PENDING', attempts = 0, last_error = '', dead_lettered_at = NULL,
        next_attempt_at = now(), lease_id = NULL, lease_until = NULL, delivery_outcome = '',
        updated_at = (extract(epoch from now()) * 1000)::bigint
    WHERE status = 'FAILED'
      AND created_at >= extract(epoch from now() - interval '48 hours') * 1000;
  ELSIF p_action = 'RECLAIM_STUCK' THEN
    UPDATE public.hnbgu_notification_outbox
    SET lease_id = NULL, lease_until = NULL, next_attempt_at = now(),
        updated_at = (extract(epoch from now()) * 1000)::bigint
    WHERE status = 'PENDING' AND lease_until IS NOT NULL AND lease_until <= now();
  ELSIF p_action IN ('REVIEWED', 'REJECTED') THEN
    UPDATE public.owner_study_drafts SET state = p_action, reviewed_by = auth.uid(), reviewed_at = now()
    WHERE id = p_id AND state = 'REVIEW';
  ELSIF p_action = 'DISMISS_DRAFT' THEN
    UPDATE public.owner_study_drafts SET state = 'REJECTED', reviewed_by = auth.uid(), reviewed_at = now()
    WHERE id = p_id AND state = 'FAILED';
  ELSIF p_action = 'RETRY_DRAFT' THEN
    UPDATE public.owner_study_drafts SET state = 'PENDING', attempts = 0, next_at = now()
    WHERE id = p_id AND state = 'FAILED';
  ELSE
    RAISE EXCEPTION 'Invalid action';
  END IF;

  IF NOT FOUND THEN RETURN FALSE; END IF;
  INSERT INTO public.monitor_control_log(actor, action, target)
  VALUES (auth.uid(), p_action, left(coalesce(p_id, ''), 200));
  RETURN TRUE;
END $$;
