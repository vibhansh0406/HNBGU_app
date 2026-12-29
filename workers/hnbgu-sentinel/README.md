# HNBGU sentinel Worker

Cloudflare Worker (cron `*/5 * * * *`) that detects changes on the watched
HNBGU listing pages and dispatches the GitHub Actions production monitor through
a GitHub App installation token. See
`.codex/decisions/ADR-20261229-monitor-worker-sentinel.md` for the design and
rollout gates.

## Behaviour

- Reads `service_monitor_state` from Supabase and fails closed on any error.
- While `paused = true`: no page fetches, no dispatch, no alerts; pending
  changes are preserved.
- Polls 7 official pages with conditional GETs and compares SHA-256 hashes.
  Validator (ETag/Last-Modified) changes with the same body do not dispatch.
- Dispatches `mode=production, origin=worker-sentinel` on a content change and
  on a 90-minute heartbeat; respects the runner's 20-minute cadence, 90-minute
  active heartbeat and a 20-minute dispatch cooldown.
- Pending change clears only after a `SUCCESS` production run started at or
  after detection (`FAILED`/`PARTIAL` keep it pending).
- `POST /diag` with `x-sentinel-key: $SENTINEL_DIAG_KEY` dispatches a
  read-only diagnostic run (`mode=diagnostic, origin=manual`). All other
  requests return 404 when the key is wrong or unset.

## Tests

```bash
cd workers/hnbgu-sentinel
node --test test/*.test.mjs
```

Tests use Node's built-in test runner and WebCrypto with no external
dependencies.

## Configuration

Non-secret vars live in `wrangler.jsonc` (`SUPABASE_URL`, `GITHUB_REPO`,
`GITHUB_REF`, `GITHUB_WORKFLOW_FILE`, `OWNER_CHAT_ID`). KV binding
`SENTINEL_STATE` uses namespace `campusone-hnbgu-sentinel-state`
(`e7fcf8f702594a819c1a425909cdc9b6`).

Secrets (set through Cloudflare Worker secrets, never committed):

| Secret | Purpose |
| --- | --- |
| `SUPABASE_SERVICE_ROLE_KEY` | `service_monitor_state` RPC + monitor telemetry |
| `TELEGRAM_BOT_TOKEN` | owner failure alerts |
| `SENTINEL_DIAG_KEY` | protects `POST /diag` |
| `GITHUB_APP_ID` | GitHub App JWT `iss` |
| `GITHUB_APP_PRIVATE_KEY` | GitHub App PEM key (PKCS#1 or PKCS#8) |
| `GITHUB_DISPATCH_TOKEN` | optional fallback PAT; omit when App creds exist |

Optional vars: `SENTINEL_DISABLED=true` disables the sentinel tick without
removing the cron.

## Deploy

```bash
cd workers/hnbgu-sentinel
CLOUDFLARE_API_TOKEN=... CLOUDFLARE_ACCOUNT_ID=... npx --yes wrangler@4 deploy
```

Secrets can be set with `wrangler secret put <NAME>` (interactive) or the
Cloudflare API `PUT /accounts/{account_id}/workers/scripts/campusone-hnbgu-sentinel/secrets`.
Never paste secret values into chat, logs, or source.

## Diagnostic check

```powershell
$key = Get-Content "$env:TEMP\opencode\sentinel-diag-key.txt" -Raw  # stored outside repo
Invoke-RestMethod -Method Post -Uri 'https://campusone-hnbgu-sentinel.vvibhansh.workers.dev/diag' -Headers @{ 'x-sentinel-key' = $key.Trim() }
```

A `{ "accepted": true, "status": 204 }` response means GitHub accepted the
diagnostic workflow dispatch; confirm the run completes in Actions without
notice writes.

## Inspecting state

The Worker persists `sentinel:state:v1` in KV (validators, content hashes,
pending change, last dispatch attempt/error, last alert time, last tick
summary). While paused, each tick writes `lastResult.skipped = "paused"`.
Monitor state is read from Cloudflare KV via the dashboard/API or
`wrangler kv key get --namespace-id e7fcf8f702594a819c1a425909cdc9b6 --remote sentinel:state:v1`.

## Rollback

- Set `SENTINEL_DISABLED=true` (stops tick work) or remove the cron trigger.
- Pause ingestion with bot `/pause` (DB) and/or repository variable
  `CAMPUSONE_HNBGU_INGESTION_PAUSED=true`.
- Revoke the GitHub App installation/key to invalidate dispatch credentials.
