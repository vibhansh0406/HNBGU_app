# ADR — HNBGU monitor change-sentinel on Cloudflare Workers + GitHub App dispatch

Status: approved by the founder on 29 December 2026 (Worker + GitHub App
option). Supersedes the scheduling mechanism of
`ADR-20261220-monitor-scheduling.md` (Supabase pg_cron + `http` + Vault PAT).
That migration (`20261220024500_hnbgu_independent_scheduler.sql`) must not be
applied; it is retained only because the local migration replay references it.

## Evidence

- GitHub Actions `schedule` cron is best-effort. Between 20 and 28 December the
  hourly monitor fired only 4–6 times per day, with gaps up to 13 h 55 min
  (on 28 December: 12:04 → 23:20 IST).
- HNBGU uploaded a circular on 28 December at ~16:29 IST (listing changed to
  28/12/2026, PDF `Last-Modified` 10:59:19 GMT). The monitor discovered it at
  23:21 IST and pushed at 23:35 IST (~7 h later). The "24 Dec" date was the
  circular's issue date, not a four-day ingestion lag.
- One notice appears on three alias listing pages. A single run that saw all
  three produced three identical digest pushes. Fixed in
  `scripts/hnbgu_monitor.py` (`dedupe_digest_items` plus per-run
  `processed_versions` discard on exception) with regression tests.
- `monitor_controls.paused` blocked only the notification outbox claim. The
  Python runner still ingested unless the GitHub repository variable
  `CAMPUSONE_HNBGU_INGESTION_PAUSED=true` was also set.

## Decision

Keep ingestion in GitHub Actions, but move change detection and dispatch to a
Cloudflare Worker cron:

1. **`campusone-hnbgu-sentinel`** (free Workers plan) runs every 5 minutes.
2. It reads `service_monitor_state` (fail-closed) and the latest production run.
   While `paused = true` it performs no page fetches, no dispatch, and no alerts.
3. It polls seven official listing/calendar pages with conditional
   `If-None-Match` / `If-Modified-Since` GETs (concurrency 3, 20 s timeout) and
   compares a SHA-256 hash of the 200 response body. ETag/Last-Modified churn
   alone is not a change. The first successful poll stores a baseline without
   dispatching.
4. On a content change it marks the affected pages pending and dispatches
   `hnbgu-monitor.yml` with `{ mode: "production", origin: "worker-sentinel" }`
   through a GitHub App installation token (RS256 JWT, PKCS#1 or PKCS#8 PEM,
   1 h token cached in KV with a 5 min refresh margin, one retry on 401).
   A scoped `GITHUB_DISPATCH_TOKEN` is only a fallback when App credentials are
   absent; the exposed legacy PAT must be revoked.
5. Dispatch gates mirror the Python run guard: no dispatch if a production run
   is fresh (started < 20 min ago) or a `RUNNING` run has a heartbeat newer than
   90 min; 20 min cooldown between dispatch attempts; a 90 min heartbeat
   dispatch keeps the monitor moving when GitHub's cron skips slots. A pending
   change clears only after a `SUCCESS` run started at/after detection; `FAILED`
   and `PARTIAL` keep it pending.
6. `POST /diag` dispatches a read-only diagnostic run only when
   `x-sentinel-key` matches `SENTINEL_DIAG_KEY`; every other request and a
   missing/wrong key return 404. The key never appears in the repo or logs.
7. Owner Telegram alerts (60 min cooldown, skippable while paused) cover
   Supabase failure, dispatch failure, and no production run starting within
   15 min of an accepted dispatch.
8. **Pause becomes authoritative in the runner.** `hnbgu_monitor.py::run()`
   calls the `service_monitor_state` RPC and returns before ingestion or push
   delivery when paused (or on policy/DB error, fail-closed). The repository
   variable `CAMPUSONE_HNBGU_INGESTION_PAUSED` remains the manual emergency
   kill switch; GitHub's native hourly cron stays as a fallback during
   observation.

The Worker and the runner share state only through Supabase and the single
production concurrency group `hnbgu-official-monitor`; dispatches are
idempotent because the runner's freshness guard rejects a second production run
for the same cycle.

## Cost and limits

Workers free tier (100k requests/day) and KV free tier (1k writes/day) are far
above ~288 cron ticks/day, 7 conditional page GETs per tick, and one KV write
per tick. Supabase calls per tick: 1 RPC + 1 telemetry query. No paid
Cloudflare features, queues, or load balancers are used.

## Verification

- Python: 222 tests pass, including pause fail-closed behaviour and digest
  dedupe.
- Worker: 18 `node:test` tests cover baseline/304, content-change dispatch,
  ETag-only churn, pending clear on `SUCCESS` and retention on `FAILED` /
  `PARTIAL`, cadence/heartbeat/cooldown decisions, pause short-circuit,
  Supabase failure fail-closed, dispatch failure and stale-run alerts, PKCS#1
  JWT signing, cached installation tokens with 401 refresh, PAT fallback, and
  `/diag` authorization.
- CI: `.github/workflows/hnbgu-sentinel-ci.yml` runs the Worker tests on
  `workers/hnbgu-sentinel/**` changes.

## Rollout gates (all mandatory before unpausing)

1. Workflow update (new `worker-sentinel` origin and automatic-monitor flag) is
   on `main`.
2. Worker deployed with KV namespace `campusone-hnbgu-sentinel-state`
   (`e7fcf8f702594a819c1a425909cdc9b6`) and secrets `SUPABASE_SERVICE_ROLE_KEY`,
   `TELEGRAM_BOT_TOKEN`, `SENTINEL_DIAG_KEY`, `GITHUB_APP_ID`,
   `GITHUB_APP_PRIVATE_KEY` set through Cloudflare; monitor stays paused.
3. `/diag` returns `{ accepted: true, status: 204 }` and the diagnostic run
   completes with no notice writes.
4. Founder approval, then unpause via bot `/resume` (DB) and remove or set
   `CAMPUSONE_HNBGU_INGESTION_PAUSED=false`.
5. Observe at least 24 h of ticks, dispatch latency, run starts/heartbeats and
   source errors; confirm no duplicate digest pushes. Retain GitHub hourly cron
   as fallback meanwhile.

## Rollback

- Pause the monitor: `/pause` in the owner bot or set
  `monitor_controls.paused` via `service_set_monitor_paused`; this stops both
  the Worker and Python ingestion. Re-set `CAMPUSONE_HNBGU_INGESTION_PAUSED=true`
  if GitHub-side blocking is also wanted.
- Disable only the sentinel: set Worker var `SENTINEL_DISABLED=true` or delete
  the Worker cron trigger (`wrangler triggers deploy` without crons / dashboard).
  GitHub's hourly cron still runs.
- Revoke the GitHub App installation or delete its key to invalidate dispatch
  credentials. No schema rollback is required; the Worker owns only its KV key
  `sentinel:state:v1`.
