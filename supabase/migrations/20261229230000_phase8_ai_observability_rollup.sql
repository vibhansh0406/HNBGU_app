-- CampusOne Phase 8 — Aggregated Terminus AI Observability (Zero Per-Request DB Writes)
-- Records one lightweight rollup row per automation run (bounded 30-day retention).
-- Never stores raw prompts, API keys, or private student PII.

CREATE TABLE IF NOT EXISTS public.ai_telemetry_rollups (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  run_at timestamptz NOT NULL DEFAULT now(),
  active_provider text NOT NULL DEFAULT '',
  active_model text NOT NULL DEFAULT '',
  docs_processed integer NOT NULL DEFAULT 0,
  deterministic_classified integer NOT NULL DEFAULT 0,
  cache_hits integer NOT NULL DEFAULT 0,
  ai_requests integer NOT NULL DEFAULT 0,
  fallback_count integer NOT NULL DEFAULT 0,
  classification_failures integer NOT NULL DEFAULT 0,
  review_routed integer NOT NULL DEFAULT 0,
  tokens_in integer NOT NULL DEFAULT 0,
  tokens_out integer NOT NULL DEFAULT 0,
  avg_latency_ms integer NOT NULL DEFAULT 0,
  provider_health jsonb NOT NULL DEFAULT '{}'::jsonb
);

CREATE INDEX IF NOT EXISTS ai_telemetry_rollups_run_at_idx
  ON public.ai_telemetry_rollups (run_at DESC);

ALTER TABLE public.ai_telemetry_rollups ENABLE ROW LEVEL SECURITY;

REVOKE ALL ON public.ai_telemetry_rollups FROM PUBLIC, anon, authenticated;
GRANT SELECT, INSERT, DELETE ON public.ai_telemetry_rollups TO service_role;

CREATE OR REPLACE FUNCTION public.campusone_record_ai_run_rollup(
  p_active_provider text,
  p_active_model text,
  p_docs_processed integer,
  p_deterministic_classified integer,
  p_cache_hits integer,
  p_ai_requests integer,
  p_fallback_count integer,
  p_classification_failures integer,
  p_review_routed integer,
  p_tokens_in integer,
  p_tokens_out integer,
  p_avg_latency_ms integer,
  p_provider_health jsonb DEFAULT '{}'::jsonb
)
RETURNS uuid
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_id uuid;
BEGIN
  INSERT INTO public.ai_telemetry_rollups (
    active_provider, active_model, docs_processed, deterministic_classified,
    cache_hits, ai_requests, fallback_count, classification_failures,
    review_routed, tokens_in, tokens_out, avg_latency_ms, provider_health
  ) VALUES (
    left(coalesce(p_active_provider, ''), 40),
    left(coalesce(p_active_model, ''), 120),
    greatest(0, coalesce(p_docs_processed, 0)),
    greatest(0, coalesce(p_deterministic_classified, 0)),
    greatest(0, coalesce(p_cache_hits, 0)),
    greatest(0, coalesce(p_ai_requests, 0)),
    greatest(0, coalesce(p_fallback_count, 0)),
    greatest(0, coalesce(p_classification_failures, 0)),
    greatest(0, coalesce(p_review_routed, 0)),
    greatest(0, coalesce(p_tokens_in, 0)),
    greatest(0, coalesce(p_tokens_out, 0)),
    greatest(0, coalesce(p_avg_latency_ms, 0)),
    coalesce(p_provider_health, '{}'::jsonb)
  )
  RETURNING id INTO v_id;

  -- Bounded 30-day retention (inline, zero extra cron needed)
  DELETE FROM public.ai_telemetry_rollups WHERE run_at < now() - interval '30 days';

  RETURN v_id;
END $$;

REVOKE ALL ON FUNCTION public.campusone_record_ai_run_rollup(
  text, text, integer, integer, integer, integer, integer, integer, integer, integer, integer, integer, jsonb
) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.campusone_record_ai_run_rollup(
  text, text, integer, integer, integer, integer, integer, integer, integer, integer, integer, integer, jsonb
) TO service_role;

-- Lightweight Terminus Super Admin AI Health Readout (owner-only, strictly aggregated)
CREATE OR REPLACE FUNCTION public.owner_ai_observability_summary()
RETURNS jsonb
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_latest jsonb;
  v_24h jsonb;
BEGIN
  IF NOT coalesce(public.campusone_is_owner(), false) OR NOT EXISTS (
    SELECT 1 FROM public.profiles WHERE id = auth.uid() AND NOT is_suspended
  ) THEN
    RAISE EXCEPTION 'Owner access required' USING ERRCODE = '42501';
  END IF;

  SELECT to_jsonb(r) INTO v_latest
  FROM (
    SELECT run_at, active_provider, active_model, avg_latency_ms, provider_health
    FROM public.ai_telemetry_rollups
    ORDER BY run_at DESC
    LIMIT 1
  ) r;

  SELECT jsonb_build_object(
    'runs_24h', count(*),
    'docs_processed_24h', coalesce(sum(docs_processed), 0),
    'deterministic_classified_24h', coalesce(sum(deterministic_classified), 0),
    'cache_hits_24h', coalesce(sum(cache_hits), 0),
    'ai_requests_24h', coalesce(sum(ai_requests), 0),
    'fallback_count_24h', coalesce(sum(fallback_count), 0),
    'classification_failures_24h', coalesce(sum(classification_failures), 0),
    'review_routed_24h', coalesce(sum(review_routed), 0),
    'tokens_in_24h', coalesce(sum(tokens_in), 0),
    'tokens_out_24h', coalesce(sum(tokens_out), 0),
    'deterministic_rate', CASE
      WHEN coalesce(sum(docs_processed), 0) > 0
      THEN round((sum(deterministic_classified)::numeric / sum(docs_processed)::numeric), 4)
      ELSE 0
    END,
    'cache_hit_rate', CASE
      WHEN coalesce(sum(docs_processed - deterministic_classified), 0) > 0
      THEN round((sum(cache_hits)::numeric / sum(docs_processed - deterministic_classified)::numeric), 4)
      ELSE 0
    END
  ) INTO v_24h
  FROM public.ai_telemetry_rollups
  WHERE run_at >= now() - interval '24 hours';

  RETURN jsonb_build_object(
    'latest_run', coalesce(v_latest, '{}'::jsonb),
    'window_24h', coalesce(v_24h, '{}'::jsonb),
    'pipeline_review_backlog', (
      SELECT count(*) FROM public.hnbgu_notice_pipeline WHERE stage = 'REVIEW_REQUIRED'
    ),
    'outbox_dead_letter', (
      SELECT count(*) FROM public.hnbgu_notification_outbox WHERE status = 'FAILED'
    )
  );
END $$;

REVOKE ALL ON FUNCTION public.owner_ai_observability_summary() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.owner_ai_observability_summary() TO authenticated;
