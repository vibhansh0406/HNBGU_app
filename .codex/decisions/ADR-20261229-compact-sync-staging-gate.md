# ADR: Gate compact sync rollout until production-equivalent validation

Status: proposed (draft integration; not approved for production).

The imported Phase 1–8 code was tested locally by the handover author. The receiving audit found the compact paths lacked a verified migration/cutover boundary, could hide legacy data, and the public-only calendar could replace the authenticated scoped snapshot. Android build and hosted services remain unverified.

Decision: keep legacy attendance and receipt sync the default. Enable the compact path only in isolated staging via `COMPACT_SYNC_ENABLED=true` (Gradle config `compact.sync.enabled=true`). Do not expose a service-role key or grant anonymous access to protected tables to make public-cache tests pass. The authenticated calendar remains authoritative; the Worker route and strict public eligibility are independently tested. No database migration or Worker deployment is authorized by this review branch.

Release gates: full Gradle CI, exact per-session and legacy/new-client parity, concurrent same-account and account-switch tests, read/unread reconciliation, verified RLS and function grants, real public origin/cache invalidation, backup/restore rehearsal, and founder approval. Never drop legacy data in the first rollout.
