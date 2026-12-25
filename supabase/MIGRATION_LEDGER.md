# CampusOne Supabase migration ledger

The production database records migration versions in `supabase_migrations.schema_migrations`.
Every version already recorded in production must have a SQL file whose numeric prefix exactly matches that version. The SQL in the restored files under this directory was recovered from the production migration ledger; it is not a no-op placeholder.

## Rules

- Never rename a migration that has already been applied in production.
- For migrations applied through an out-of-band SQL/MCP path, restore the recorded version and exact SQL in this repository before enabling Supabase GitHub branching.
- New schema changes must use a unique version greater than the latest production migration and must be added to the migration bootstrap workflow.
- Do not replay the historical `202612050002_fix_notice_feed_rls.sql` policy. Its older author-college predicate predates HNBGU_AUTO student visibility and can hide automated official notices.
- `hnbgu_notification_outbox` is intentionally server-only: RLS is enabled, with access reserved for the service role.
- The HNBGU official PDF bucket remains private. Authenticated students can read official documents; only the monitor service role writes them.
- Production ingestion is scheduled hourly (every 60 minutes). It is default-on after this backend rollout. Set the GitHub Actions repository variable `CAMPUSONE_HNBGU_INGESTION_PAUSED=true` only as an emergency pause switch. Diagnostics remain dry-run.

## Verification

`.github/workflows/verify-migrations.yml` builds the historical schema baseline, replays the post-baseline migrations in order, and asserts key RPCs, RLS, notice visibility, private storage, notification outbox isolation, academic routing, and the delete-aware sync fingerprint.
