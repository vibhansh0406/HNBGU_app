# Phase 10.1 — Bounded backfill and RLS follow-up

## Scope

Draft against PR #169 / 7491ef7. Do not deploy or enable compact sync. No production data has been written.

The live, read-only notices policy audit found none of the three suspected legacy blanket policies. The hosted DB uses notices_select_unified and scoped write policies; absence of these three policies is not a comprehensive security certification. Do not apply an emergency DROP absent evidence.

## Attendance backfill

The previous script used one transaction for every user. The new script handles 1–50 users per independently committed batch, uses set-based canonical comparisons, invokes the existing slot-index-preserving helper only for differences, and checks full batch parity before committing. Lock and statement timeouts bound interference with legacy writers. Compact writing clients must be disabled; any active non-legacy semester partition is rejected rather than guessed. Legacy logs have no semester key: 262 is the existing compatibility partition, not the current academic semester.

Use isolated staging only initially. Set STAGING_SUPABASE_DB_URL securely (not on the command line). Run:

```sh
python3 supabase/scripts/run_attendance_backfill.py \
  --staging-ref "$STAGING_PROJECT_REF" \
  --checkpoint /path/to/protected/staging-backfill-checkpoint.json \
  --legacy-authoritative
```

The runner requires a matching hosted staging ref and rejects the known production project. It adjusts batch sizes, retries bounded lock/timeouts, saves its checkpoint only after successful commit, and performs final parity. If a batch cannot pass, the cursor stays unchanged. Save the checkpoint outside the repository. Do not run concurrent backfills or use a production DSN. A new checkpoint from empty cursor can reconcile again after changes. Diagnostics (invalid UUID/date, duplicate canonical keys, unmarked rows) require review before cutover. This does not make compact writes safe concurrently with backfill.

## RLS

The existing draft Phase 9 migration now also wraps the verified historical owner_manage predicates in uncorrelated SELECTs for USING and WITH CHECK. It leaves the consolidated schema alone and rejects unfamiliar legacy policy shape. Existing role regression tests plus a structural check run in CI.

## Load-test safety

The k6 handover now accepts explicitly matched STAGING_SUPABASE_URL, STAGING_PROJECT_REF, STAGING_SUPABASE_ANON_KEY, TEST_USER_JWT, and optional STAGING_PUBLIC_CACHE_URL (separately named staging Worker). It rejects the production project, sets check/drop thresholds, and labels response size estimates accurately. One JWT is not a model of 4,000 distinct accounts.

## Gates still required

- CI results for this exact change, 500,163-row synthetic parity and runtime/WAL measurements.
- Hosted staging schema with actual UUID FKs and policies, isolated public cache, real gzip verification, and staging load testing.
- Android physical-device account changes, offline recovery and mixed APK tests.
- Public edge wrappers alone do not prove meaningful Android traffic offload.

Do not retire any legacy tables or publish an APK without founder approval.
