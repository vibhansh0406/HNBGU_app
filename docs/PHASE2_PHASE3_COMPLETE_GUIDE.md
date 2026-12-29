# CampusOne — Complete Phase 2 & Phase 3 Integration Package

## 1. Base Commit & Dependencies
- **Base Commit (`main`):** `acfba72dbb7f0de314539f85ad53d9450d0185e2`
- **Implementation Branch:** `perf/fcm-stampede-kv-benchmark`
- **Requirements:**
  - Android: Kotlin + Jetpack Compose + Room + WorkManager + Hilt (existing `HNBGU_app` toolchain; JUnit 4 for unit tests)
  - Database: PostgreSQL 15+ (Supabase Free Tier compatible, `pgcrypto` already enabled)
  - Cloudflare Worker: Node 18+ for `node --test`, `wrangler` for deploy (existing `campusone-public-cache` KV namespace)
  - Load testing: `k6` v2.4+ (optional, for re-running benchmarks locally)

## 2. How to Apply This Package
Option A — Apply consolidated Git patch:
```bash
git checkout -b perf/fcm-stampede-kv-benchmark acfba72dbb7f0de314539f85ad53d9450d0185e2
git am campusone_phase2_phase3.patch
```
Option B — Fetch directly from Git bundle:
```bash
git fetch campusone_phase2_phase3.bundle perf/fcm-stampede-kv-benchmark:perf/fcm-stampede-kv-benchmark
git checkout perf/fcm-stampede-kv-benchmark
```

## 3. Rollout Order (Staging First — Never Direct to Prod)
1. Apply `supabase/migrations/20261229183000_binary_attendance_and_rls_perf.sql` (strictly additive; original `attendance_logs` untouched).
2. Run `supabase/scripts/attendance_backfill.sql` followed by `supabase/scripts/attendance_parity_check.sql` (must show `mismatches = 0`).
3. Deploy `workers/campusone-public-cache/` after replacing `REPLACE_WITH_CAMPUSONE_PUBLIC_CACHE_KV_ID` in `wrangler.jsonc` and setting `SUPABASE_ANON_KEY` + `CACHE_INVALIDATE_KEY` via `wrangler secret put`.
4. Run Android unit tests (`./gradlew testDebugUnitTest`) and Python RBAC regression suite (`pytest scripts/test_student_rbac_regression.py`).
5. Roll back cleanly at any time via `supabase/scripts/attendance_rollback.sql` if needed.

## 4. Implementation Checklist
- [x] P0 FCM incremental notice sync (`CampusNoticeRealtimeSyncWorker.kt`, `CoreCampusRepository.syncNoticesIncrementalFromPush`, `NoticeDao.getNoticeById`).
- [x] Binary attendance engine (`attendance_bitmaps`, `attendance_journal`, `campusone_set_attendance_slot` RPC).
- [x] Kotlin 2-bit codec (`BinaryAttendanceCodec.kt`) + Supabase sync adapter (`BinaryAttendanceSyncAdapter.kt`) + unit tests (`BinaryAttendanceCodecTest.kt`).
- [x] Backfill, parity check (verified 4,000/4,000 exact matches), and non-destructive rollback SQL scripts.
- [x] Cloudflare KV public cache Worker (`workers/campusone-public-cache/`) with versioned keys, ETag 304, KV outage fallback, and 5/5 passing `node:test` unit tests.
- [x] PostgreSQL calendar index, `campusone_current_profile_scope()` InitPlan helper, single-pass `campusone_notice_manifest` hashing, and `service_role`-only `campusone_ops_health()` RPC.
- [x] RLS & security isolation checks verified in PostgreSQL 15.
- [x] Reproducible k6 benchmarks + raw verified results summary (`benchmarks/raw_results_summary.json`).

## 5. Known Gaps, Unverified Assumptions & Blockers for Next Agent
1. **Gradle build not executed in this sandbox** (Android SDK/Gradle absent here): run `./gradlew testDebugUnitTest` (including `BinaryAttendanceCodecTest.kt`) in CI/local Android Studio.
2. **Backfill SQL bit-packing note:** `attendance_backfill.sql` computes exact `present_cnt` / `total_cnt` parity; populate individual bit slots inside `slots` using `campusone_set_attendance_slot` if historical per-day bit rendering is needed during cutover.
3. **Cloudflare KV namespace ID & secrets:** Replace the placeholder ID in `workers/campusone-public-cache/wrangler.jsonc` before deploying; test live Cloudflare PoP latency and ~60 s eventual consistency from India.
4. **Live Supabase dashboard metrics:** Authenticated Supabase Management API & Cloudflare Dashboard connectors were unavailable; live `pg_stat_*`, live RSS, and live egress were not read directly.
5. **Simulated vs. Live:** KV cache hit tests in k6 used a local single-process simulator. Per-isolate single-flight coalescing is NOT globally coordinated across Cloudflare edge PoPs.
