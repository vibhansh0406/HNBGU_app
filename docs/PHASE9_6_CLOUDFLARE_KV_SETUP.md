# Phase 9.6 — Cloudflare KV Public Cache Setup & Secret Requirements

> **Status:** Configuration template only. No production KV namespace was created, modified, or deployed in this phase. Founder approval is required before provisioning or deploying production resources.

## 1. Existing placeholder configuration

File: `workers/campusone-public-cache/wrangler.jsonc`

- `binding`: `PUBLIC_CACHE`
- `id`: `"REPLACE_WITH_CAMPUSONE_PUBLIC_CACHE_KV_ID"` (intentionally left as a placeholder — never commit a fabricated ID or production credential).
- `vars`:
  - `SUPABASE_URL`: `https://eorgwoncslexxzauziwi.supabase.co`
  - `PUBLIC_TTL_SECONDS`: `"300"` (Worker clamps to `60..3600` s; KV `expirationTtl` capped at `7200` s).

## 2. Create the KV namespace (operator / founder step)

Run from `workers/campusone-public-cache/` using an authenticated Wrangler session:

```bash
npx wrangler kv namespace create PUBLIC_CACHE
```

Copy the returned namespace `id` into `workers/campusone-public-cache/wrangler.jsonc` replacing `REPLACE_WITH_CAMPUSONE_PUBLIC_CACHE_KV_ID`.

For an isolated staging Worker, create a separate staging namespace (`PUBLIC_CACHE_STAGING`) and deploy with `--env staging` so staging invalidations never touch production keys.

## 3. Required Cloudflare Worker secrets (NEVER commit)

Generate a cryptographically random invalidation token (at least 32 bytes):

```bash
openssl rand -hex 32
```

Upload both secrets via Wrangler (interactive prompt; never pass on the shell command line or commit to Git):

```bash
npx wrangler secret put SUPABASE_ANON_KEY
npx wrangler secret put CACHE_INVALIDATE_KEY
```

Security invariants enforced in `workers/campusone-public-cache/src/index.js`:

- `SUPABASE_ANON_KEY` **must** be the public anon JWT; the Worker explicitly decodes the JWT payload and rejects any token with `role === "service_role"`.
- `CACHE_INVALIDATE_KEY` is verified with SHA-256 constant-time comparison (`timingSafeEqualSecret`). Missing or mismatched tokens return HTTP `401`.
- KV failures during invalidation return HTTP `503` (never fake `200`).

## 4. Required GitHub Actions repository settings

| Type | Name | Purpose |
| --- | --- | --- |
| Variable | `PUBLIC_CACHE_URL` | HTTPS base URL of deployed `campusone-public-cache-worker` (e.g. `https://campusone-public-cache-worker.<subdomain>.workers.dev`). Consumed by `build.yml`, `release.yml`, and `hnbgu-monitor.yml`. |
| Secret | `CACHE_INVALIDATE_KEY` | Exact same >=32-byte value uploaded to Cloudflare Worker secret `CACHE_INVALIDATE_KEY`. Consumed only by `hnbgu-monitor.yml` production runs. |

`hnbgu-monitor.yml` is fail-soft when either setting is omitted: ingestion continues without error and skips cache invalidation.

## 5. Free-tier KV budget check

- Cloudflare Workers KV Free Tier: 100,000 reads/day, 1,000 writes/day, 1 GB storage.
- Expected writes with Phase 9.6 wiring:
  - `hnbgu-monitor.yml` runs hourly (24 runs/day).
  - Normal publish batches non-urgent notices into **at most 1** invalidation write at end of run (`dataset=notices`).
  - Urgent notices and `publish_academic_events` / `hide_existing_notice` invalidate immediately.
  - Typical KV writes: ~5–40/day (plus cache-miss refreshes: 1 write per dataset per PoP miss after invalidation/TTL), well below 1,000 writes/day.
- Admin/manual notice edits or deletes via Supabase Dashboard/app do not yet trigger a webhook; they propagate within `PUBLIC_TTL_SECONDS` (default 300 s) unless a separate database webhook calling `POST /v1/public/invalidate?dataset=notices` is approved and wired.

## 6. Post-deploy verification (staging first)

```bash
# 1. Health check (confirm kv_bound: true)
curl -sfS "$PUBLIC_CACHE_URL/health"

# 2. Public feeds return 200 (not 502) and strict allowlisted columns only
curl -sS -D - "$PUBLIC_CACHE_URL/v1/public/notices" -o /tmp/pub-notices.json | grep -iE 'HTTP/|etag|cache-control|x-campusone-cache'
curl -sS -D - "$PUBLIC_CACHE_URL/v1/public/calendar" -o /tmp/pub-cal.json | grep -iE 'HTTP/|etag|cache-control|x-campusone-cache'

# 3. Verify conditional 304 and unauthorized invalidation rejection (401)
curl -sS -o /dev/null -w "%{http_code}\n" -X POST "$PUBLIC_CACHE_URL/v1/public/invalidate?dataset=notices"
```

## 7. Rollback

1. Unset `PUBLIC_CACHE_URL` GitHub variable (or roll back `workers/campusone-public-cache` via `npx wrangler rollback`).
2. Android clients fail open cleanly and keep authoritative Supabase sync running with zero data loss.
