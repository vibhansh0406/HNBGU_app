# ADR — independent scheduling for HNBGU ingestion

Status: proposed (founder approval and production cutover required; no live
scheduler change in the fetch-hardening PR).

## Evidence

On 19–20 December 2026, production runs 553–558 started roughly 3–6 hours
apart despite a configured 20-minute GitHub Actions cron. Runs 555–557
recorded source timeouts on different official listing URLs. Run 558 fetched
28/28 pages successfully. The gap is not just a stale UI indicator.

## Proposal

Use Supabase Cron (pg_cron) as an independent, durable dispatcher; retain the
existing Python runner for PDF extraction, OCR, validation and publication.
The hosted database exposes pg_cron and pg_net as available extensions; neither
was installed at investigation time. Vault is already installed. No new paid
service, mobile secret, or public endpoint is needed.

Every five minutes, a small transaction checks whether a production cycle is
due (20 minutes since the previous start), has an active workflow, or has a
recent accepted dispatch awaiting startup. Only if due, enqueue a GitHub
workflow_dispatch HTTP POST through pg_net for the fixed main-branch monitor.
Persist request ID, timestamps, and response status (not request headers or
response body). A successful HTTP response is a dispatch acceptance, not proof
of a successful ingestion. Reconcile asynchronously with monitor telemetry.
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

1. Review this ADR and authorize the migration separately. Preserve existing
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
- https://supabase.com/docs/guides/database/extensions/pg_net
- https://supabase.com/docs/guides/database/vault
- https://docs.github.com/en/rest/actions/workflows#create-a-workflow-dispatch-event
