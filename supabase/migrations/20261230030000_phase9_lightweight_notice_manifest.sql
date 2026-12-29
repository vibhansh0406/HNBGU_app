-- ============================================================================
-- CampusOne Phase 9 Task 5 — Lightweight Notice Manifest v2 (Egress Reduction)
--
-- Root cause of ~15 KB zero-change manifest:
--   public.campusone_notice_manifest(p_section, p_known) returned one
--   {"k":"<64-char sha256>"} JSON object (~74 bytes) for every unchanged row
--   (200 rows ≈ 14.8 KB raw; 300 rows ≈ 22.2 KB raw) even when zero notices
--   were added, edited, or deleted.
--
-- Fix (backward compatible — legacy 2-arg RPC untouched):
--   - Add public.campusone_notice_manifest_v2(p_section, p_known, p_manifest_hash)
--     running as SECURITY INVOKER so caller RLS still executes BEFORE LIMIT 300.
--   - Computes ordered manifest digest m = sha256(string_agg(k, ',' ORDER BY created_at DESC, id)).
--   - Zero-change fast path: when p_manifest_hash = m, returns
--     {"unchanged":true,"m":"<64-char sha256>"} (~88 bytes raw, ~99.4%+ smaller).
--   - Changed path (single DB roundtrip — avoids double-hit on 4,000-device bursts):
--     returns {"unchanged":false,"m":"<64-char sha256>","rows":[...]} where
--     rows already present in p_known (full 64-char or 16-char hex prefix) emit
--     only the 16-char prefix string instead of a 74-byte object, and new/edited
--     rows emit {"k":"<64-char sha256>","v":"<row json>"}.
--
-- Transaction-compatible (no BEGIN/COMMIT), idempotent.
-- ============================================================================

CREATE OR REPLACE FUNCTION public.campusone_notice_manifest_v2(
  p_section text,
  p_known jsonb DEFAULT '{}'::jsonb,
  p_manifest_hash text DEFAULT NULL
) RETURNS jsonb
LANGUAGE sql
STABLE
SECURITY INVOKER
SET search_path = pg_catalog, public
AS $fn$
  WITH feed AS MATERIALIZED (
    SELECT id, section_key, title, body, attachment_url, attachment_type, is_pinned, is_hidden,
           category, priority, is_official, author_uid, author_name, author_role, created_at,
           audience, source_url, source_origin
    FROM public.notices
    WHERE section_key IN (p_section, 'global')
      AND created_at >= (extract(epoch from now()) * 1000)::bigint - 31536000000
    ORDER BY created_at DESC, id
    LIMIT 300
  ), serialized AS MATERIALIZED (
    SELECT f.id, f.created_at, row_to_json(f)::text AS payload
    FROM feed f
  ), entries AS MATERIALIZED (
    SELECT s.id, s.created_at, s.payload,
           encode(sha256(convert_to(s.payload, 'UTF8')), 'hex') AS k
    FROM serialized s
  ), keyed AS MATERIALIZED (
    SELECT e.id, e.created_at, e.payload, e.k,
           left(e.k, 16) AS kp,
           count(*) OVER (PARTITION BY left(e.k, 16)) AS kp_cnt
    FROM entries e
  ), digest AS MATERIALIZED (
    SELECT encode(
      sha256(convert_to(coalesce(string_agg(k, ',' ORDER BY created_at DESC, id), ''), 'UTF8')),
      'hex'
    ) AS m
    FROM keyed
  )
  SELECT CASE
    WHEN p_manifest_hash IS NOT NULL AND p_manifest_hash = d.m THEN
      jsonb_build_object('unchanged', true, 'm', d.m)
    ELSE
      jsonb_build_object(
        'unchanged', false,
        'm', d.m,
        'rows', coalesce((
          SELECT jsonb_agg(
            CASE
              WHEN e.kp_cnt = 1
                AND (coalesce(p_known, '{}'::jsonb) ? e.k
                     OR coalesce(p_known, '{}'::jsonb) ? e.kp)
              THEN to_jsonb(e.kp)
              ELSE jsonb_build_object('k', e.k, 'v', e.payload)
            END
            ORDER BY e.created_at DESC, e.id
          )
          FROM keyed e
        ), '[]'::jsonb)
      )
  END
  FROM digest d;
$fn$;

REVOKE ALL ON FUNCTION public.campusone_notice_manifest_v2(text, jsonb, text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.campusone_notice_manifest_v2(text, jsonb, text) TO authenticated;

NOTIFY pgrst, 'reload schema';
