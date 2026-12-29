# ADR — independent scheduling for HNBGU ingestion

Status: **superseded** on 29 December 2026 by
`ADR-20261229-monitor-worker-sentinel.md` (Cloudflare Worker change-sentinel +
GitHub App dispatch). The Supabase pg_cron/`http`/Vault scheduler described
here was never cut over and its migration (`20261220024500_hnbgu_independent_scheduler.sql`)
must not be applied. Kept for historical context only.

## Evidence

On 19–20 December 2026, production runs 553–558 started roughly 3–6 hours
apart despite a configured 20-minute GitHub Actions cron. Runs 555–557
recorded source timeouts on different official listing URLs. Run 558 fetched
28/28 pages successfully. The gap is not just a stale UI indicator.

## Proposal

Use Supabase Cron (pg_cron) as an independent, durable dispatcher; retain the
existing Python runner for PDF extraction, OCR, validation and publication.
The hosted database exposes pg_cron and http as available extensions; neither
was installed at investigation time. Vault is already installed. Initial pg_net
CI showed platform-owned queue grants could not be safely revoked by the migration role;
use the bounded HTTP extension instead to avoid persisting a credential in that queue. No new paid
service, mobile secret, or public endpoint is needed.

Every five minutes, a small transaction checks whether a production cycle is
due (20 minutes since the previous start), has an active workflow, or has a
recent accepted dispatch awaiting startup. Only if due, make a GitHub
workflow_dispatch HTTPS POST via the HTTP extension with a 10-second total
timeout and five-second connect timeout for the fixed main-branch monitor.
Persist timestamps and status only (not headers or body). A successful HTTP
response is a dispatch acceptance, not proof of successful ingestion. Compare
with monitor telemetry on each subsequent tick.
Use a singleton locked state row; suppress duplicate dispatches and bound
retries. Retry transport/429/5xx failures with backoff; surface 401/403 and
missing Vault credential as configuration errors without a busy loop.
Keep the existing repository production kill switch; preserve GitHub's native
cron as a backup with a shared freshness/overlap guard and a single production
concurrency group. PR source validation stays read-only.

A scoped GitHub credential needs Actions write permission only for
vibhansh0406/HNBGU_app, stored in Supabase Vault through the owner's secure
setup. No token in SQL committed to source control, app, logs, or chat.
Dispatcher state and functions must be private, invoker-only where possible,
with RLS on every new table and no anon/authenticated execution grants.
The only outbound dispatch destination is the fixed GitHub REST API workflow.

## Verification and rollout gates

1. Review and authorize the live migration/cutover separately. Preserve existing
   runner and student/owner authorization.
2. Test the extensions and migrations in a disposable database; exercise
   missing credentials, HTTP failure, accepted-but-not-started requests,
   duplicate tick, active runner, and pause/rollback.
3. Dispatch a diagnostic workflow first: validate source listings and confirm
   dispatch acceptance and run telemetry without publishing notices.
4. Enable production dispatcher explicitly after approval, observe at least
   24 hours of actual starts/heartbeat/completion and source error rates,
   confirm no duplicate publications or notifications; retain fallback.
5. Roll back by disabling the dispatcher job using documented cron functions
   and disabling its dispatch credential; existing GitHub schedule remains.
   Do not delete historical audit or monitor data during cutover.

Target: attempt every eligible 20-minute cycle when the runner is idle;
overdue alarms based on actual start/heartbeat. Neither Supabase Cron,
GitHub Actions runner availability, nor the university website provides a
guarantee of exactly 20-minute delivery. Long cycles and outages are surfaced.

## Scaling

Ingestion is a single server-side workload independent of the number of
students. Reuse source/PDF identities, honor upstream rate limits, bound
parallel fetches, preserve retryable failures and private review, and measure
DB/storage/egress limits. A 4,000-student capacity claim requires synthetic
load tests of read/sync/push paths and actual free-tier resource measurements;
do not run stress tests against production without approval.

References:
- https://supabase.com/docs/guides/cron/quickstart
- https://supabase.com/docs/guides/database/extensions/http
- https://supabase.com/docs/guides/database/vault
- https://docs.github.com/en/rest/actions/workflows#create-a-workflow-dispatch-event

## Operational runbook (after reviewed migration and workflow merge)

The migration creates a disabled singleton and the five-minute cron job. Confirm
its state with the owner's SQL Editor (do not query decrypted secrets or queue
headers). Provision a fine-grained GitHub personal access token restricted to
this repository, with Actions write permission, in Vault under the exact name
`campusone_monitor_actions_dispatch_token`; set an expiration and rotate it
before expiry. Never paste the credential into a chat or commit it. The default
GitHub schedule remains independent of this credential.

**One-shot diagnostic:** after migration and new workflow are on main:
```sql
update campusone_monitor_private.dispatch_state
set enabled=true, mode='diagnostic', next_attempt_at=null
where singleton;
select campusone_monitor_private.dispatch_tick();
```
Confirm the dispatch completes in GitHub in diagnostic mode, and observe
`last_outcome`, `last_http_status` in the singleton. A diagnostic automatically
disarms after its dispatch attempt. No notice writes.

**Enable production:** only after the diagnostic succeeds and founder authorizes:
```sql
update campusone_monitor_private.dispatch_state
set enabled=true, mode='production', next_attempt_at=null
where singleton;
```
Inspect the singleton status and compare with actual runner starts in the
Terminus monitor. Do not expose private dispatcher tables via PostgREST.
To pause new dispatches, update `enabled=false`; to pause all production
ingestion also set the existing GitHub variable
`CAMPUSONE_HNBGU_INGESTION_PAUSED=true`. Requests already accepted by GitHub
may still be queued. Check active workflows before considering cutover complete.

Automatic jobs recheck latest actual production telemetry after GitHub runner
queueing. A recent run or an active heartbeat skips ingestion. If the database
is unavailable, the guard fails closed rather than publishing untracked.
Explicit owner production dispatches retain their existing semantics.
