# ADR 2026-12-24 — Redis cache, edge caching, and async outbox queue

## Status
Accepted (founder approved 2026-12-24).

## Context
The public website backend is Cloudflare Pages Functions (`website/functions/`)
plus Supabase (service role). It currently uses a per-isolate in-memory Map for
form rate limiting and only HTTP `Cache-Control` for `/api/version` and
`/status`. The request: add Redis, caching, a queue, and load balancing.

Constraints (`AGENTS.md`): free tiers only, no card-gated services.

## Decision
1. **Redis** → Upstash Redis (serverless REST, free tier, no card). Used for a
   distributed fixed-window rate limit (replacing the per-isolate Map) and as an
   L2 cache for `/api/version` and `/status`.
2. **Caching** → Cloudflare Cache API (`caches.default`) as L1 plus
   `Cache-Control: s-maxage + stale-while-revalidate`; Upstash as L2.
3. **Queue** → Supabase `public_jobs` outbox table (RLS on, service-role only),
   drained by `POST /api/queue/drain`, which forwards jobs to a configured
   `QUEUE_WEBHOOK_URL`. Enqueue only runs when a consumer is configured, so jobs
   never accumulate without a drain.
4. **Load balancing** → not added. Cloudflare's edge is already global anycast;
   Cloudflare Load Balancing is a paid add-on and out of scope. Supabase
   Supavisor handles DB connection pooling.

## Consequences
- All components are free-tier and degrade gracefully: with no Upstash env the
  rate limit falls back to the in-memory limiter; with no `QUEUE_WEBHOOK_URL` the
  outbox is not used.
- New env: `UPSTASH_REDIS_REST_URL`, `UPSTASH_REDIS_REST_TOKEN` (optional),
  `QUEUE_WEBHOOK_URL`, `QUEUE_DRAIN_SECRET` (required whenever the drain
  endpoint is used; the endpoint fails closed without it).
- Queue delivery is at-least-once; jobs are marked `running` then `done`/`failed`.

## Alternatives considered
- Cloudflare Queues — requires Workers Paid plan (rejected: paid).
- Cloudflare Load Balancing — paid (rejected).
- QStash — viable but adds a vendor; Supabase outbox keeps it in-stack and free.
