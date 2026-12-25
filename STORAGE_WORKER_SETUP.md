# CampusOne storage and sync

## Deployed services

The Android client uses Supabase Auth and Postgres. CampusOne's production project defaults to https://campusone-storage-infrastructure.vvibhansh.workers.dev for eligible study resources. Other projects require their own storage.api.url. Changing the production origin also requires updating the database link validator and keeping old download URLs accessible.

- Worker code and deployment settings live in the private vibhansh0406/campusone-storage-infrastructure repository.
- The Worker uses the private vibhansh0406/campusone-storage-objects repository on main for PDF and JPEG study resources up to 5 MiB. Keep both server credentials in Worker secrets. Never copy them into the APK or logs.
- Notices and larger files use the existing Supabase path. For eligible official PDFs the app checks the university download against the stored SHA-256 hash and falls back to the signed Supabase copy on failure.
- A Worker upload moves from pending to ready after a successful GitHub write. Android then links the object to study_resources. Every download checks the active account and published material through the caller's row policies before reading cached bytes. Failed or unlinked objects require reconciliation.
- Git history retains old objects. Treat this as a pilot for non-sensitive study materials. Keep the object UUID contract if the origin changes.

## Verification before rollout

Use a disposable PDF on a publisher account. Check the linked hash, owner, byte count and destination. Verify an intended student can open it, an unrelated student cannot, and an already cached download is denied after hiding the material. A configured health response alone cannot establish repository write access.

Check the timestamp and result in hnbgu_monitor_runs after a scheduled run. Push CI runs tests only. The workflow requests a run every 60 minutes (hourly). New detailed traces starting 19 December 2026 UTC expire after three days on production runs. Run summaries keep the existing 45-day window.

## Capacity checks

Inspect database size, the largest tables, monthly egress and object storage separately. At 4,000 active students a 5 GB monthly uncached transfer allowance averages 1.25 MB per student across all services before other traffic. A burst of 4,000 one-megabyte fallback PDF downloads alone would use about 4 GB. Watch the fallback rate, notification fanout and notice_reads growth.

The notice manifest is an ordered, RLS-filtered snapshot. The app sends known digests and only needs new payloads. Missing entries disappear when Room reconciles the feed. Invalid cache data falls back to a complete authorized read.

A local sequential fixture with simplified policies used 4,000 profiles, one token per user and 400,000 read receipts. These tables plus 100 synthetic notices used about 94.5 MB with the original indexes. This estimate excludes Auth, notification copies, telemetry, other tables and concurrent load. Validate realistic bursts on a staging project before opening registration campus-wide.
