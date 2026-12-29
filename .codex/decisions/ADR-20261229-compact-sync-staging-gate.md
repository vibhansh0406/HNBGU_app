# ADR: Gate compact sync rollout until production-equivalent validation

Status: proposed (draft integration; not approved for production).

The imported Phase 1–8 code was tested locally by the handover author. The receiving audit found the compact paths lacked a verified migration/cutover boundary, could hide legacy data, and the public-only calendar could replace the authenticated scoped snapshot. Android build and hosted services remain unverified.

Decision: keep legacy attendance and receipt sync the default. Enable the compact path only in isolated staging via `COMPACT_SYNC_ENABLED=true` (Gradle config `compact.sync.enabled=true`). Do not expose a service-role key or grant anonymous access to protected tables to make public-cache tests pass. The authenticated calendar remains authoritative; the Worker route and strict public eligibility are independently tested. No database migration or Worker deployment is authorized by this review branch.

Release gates: full Gradle CI, exact per-session and legacy/new-client parity, concurrent same-account and account-switch tests, read/unread reconciliation, verified RLS and function grants, real public origin/cache invalidation, backup/restore rehearsal, and founder approval. Never drop legacy data in the first rollout.

Receiving audit against hosted schema metadata (read-only): `notice_reads.notice_id` is UUID with FK to UUID `notices.id`; the historical CI snapshot omits the read receipt table and has text notice IDs. UUID trigger handling and index-preservation checks were corrected. Only `notices_section_created_idx` existed in hosted metadata; never drop it unless the equivalent survivor exists. `supabase/scripts/notice_read_backfill.sql` is a staging-only one-way bootstrap with a missing-receipts assertion, not a release authorisation. Existing legacy read receipts have UUID foreign keys and a per-user delete policy is required. Hosted staging must verify these FKs and mixed-client behavior; the isolated fixture does not emulate FKs.

FCM jobs use a per-account durable sequence, not KEEP (which drops triggers while running). Notice-only work must not mark the complete core fingerprint fresh, and same-ID corrections must be fetched. This prioritizes delivery correctness; benchmark repeated push bursts again before interpreting prior egress projections.

Phase 7 follow-up: compact tables revoke client write privileges and expose only bounded, authenticated mutation RPCs. The single-session entry point and batch share validation; the internal attendance helper is not exposed to authenticated/anon. Existing legacy mirrors remain privileged triggers. CI now exercises the RPC boundary with active/suspended synthetic users. This does not change the staging/cutover gate.
