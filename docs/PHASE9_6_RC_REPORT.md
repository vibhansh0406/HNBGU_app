# CampusOne Phase 9.6 — Release Candidate Integration & Capacity Report

> **Recommendation: `NO-GO FOR PRODUCTION`** (ready for **staging validation and founder review** once CI passes on this draft PR).  
> No production migrations, Cloudflare resources, KV namespaces, APKs, or merges to `main` were executed.

## 1. Integration Lineage

Branch: `perf/phase9-release-candidate` (base: PR #163 `perf/phase1-8-handover-integration` at `3ea4cd6`).

Integrated in dependency order:

1. `origin/main` cherry-pick `058316e` (`com.google.gms.google-services` `4.4.2` → `4.6.0`).
2. PR #164 (`perf/phase9-task1-notices-rls-initplan`, `8333d7d`) — Notices RLS InitPlan helper + policies.
3. PR #165 (`perf/phase9-task2-attendance-parity`, `206f183`) — Attendance parity normalization & backfill scripts.
4. PR #166 (`perf/phase9-task3-public-edge-cache`, `91f3404`) — Hardened public-feed RPCs & Worker 502 fix.
5. PR #167 (`perf/phase9-task4-android-cache-integration`, `27135e6`) — `PublicEdgeCacheClient`, `PublicCachePolicy`, `ensureAccountScope`.
6. PR #168 (`perf/phase9-task5-egress-reduction`, `9812c4a`) — Lightweight `campusone_notice_manifest_v2` & 6 h calendar cadence.
7. Phase 9.6 integration fixes:
   - Dropped legacy blanket permissive `public.notices` policies (`campusone_read_notices`, `notices_select`, **`campusone_staff_write_notices`**) inside `20261230000000_phase9_notices_rls_initplan.sql`, removed test-only `DROP POLICY` masking, added CI absence assertion and CR write-isolation checks, fixed missing-profile trigger fixture (`campusone_on_auth_user_created`), and verified preserved hosted `notices_approved_moderator_global_auto_select` branch.
   - Added `BinaryAttendanceSyncAdapter.parseClearEntries` + lazy snapshot resolution for legacy `att-...` IDs, 200-entry batch chunking, `applied` count check, and `BinaryAttendanceClearTest.kt`.
   - Wired fail-soft HTTPS-only `invalidate_public_cache()` in `scripts/hnbgu_monitor.py` + `.github/workflows/hnbgu-monitor.yml` (immediate invalidation on `hide_existing_notice`, urgent `publish_notice`, and `publish_academic_events`; batched end-of-run flush for non-urgent notices) + unit tests.
   - Added `supabase/migrations/20261230040000_phase9_6_calendar_fingerprint.sql` + `supabase/tests/phase9_6_calendar_fingerprint.sql` and wired `CoreCampusRepository` to skip redundant 6 h calendar downloads when unchanged and refresh immediately on updates (0 extra HTTP calls; backward compatible with old APKs).
   - Fixed `24-char` → `16-char` prefix comment typo in `20261230030000`.
   - Documented KV namespace & secret setup in `docs/PHASE9_6_CLOUDFLARE_KV_SETUP.md` (placeholder preserved in `wrangler.jsonc`).
   - Added `perf/phase1-8-handover-integration` (the RC PR base branch) to `.github/workflows/build.yml` and `.github/workflows/hnbgu-monitor.yml` `pull_request.branches` so Android Gradle release build, unit tests, emulator smoke test, and monitor tests run on the RC PR.
   - Added `benchmarks/phase9_6_k6_handover.js` for independent staging load testing.

## 2. Critical Security Discovery: Skipped Migration & Legacy Permissive Policies

Investigating PR #164's CI failure (`CR visibility mismatch: all 7 non-hidden rows`) uncovered **three** legacy permissive policies surviving `supabase/schema.sql` replay:

| Policy | Source | Scope | Risk | Resolution |
| --- | --- | --- | --- | --- |
| `campusone_read_notices` | `schema.sql:1128` | `SELECT TO public USING (true)` | Anonymous full-table read if `anon` holds GRANT; dropped by skipped `20261123195042` | Dropped idempotently in `20261230000000`; `anon` revoked in `20261230020000`; asserted absent in CI |
| `notices_select` | `schema.sql:1875` | `SELECT TO authenticated USING (true)` | Bypassed college/audience scoping; dropped by skipped `20261123195042` | Dropped idempotently in `20261230000000`; asserted absent in CI |
| **`campusone_staff_write_notices`** | **`schema.sql:2239`** | **`FOR ALL TO authenticated USING (campusone_is_staff())`** | **Never dropped by any prior migration.** Allowed ANY active `CR` or unapproved `MODERATOR` to `SELECT`/`INSERT`/`UPDATE`/`DELETE` every non-hidden notice across all campuses, including `HNBGU_AUTO` | **Dropped idempotently in `20261230000000`**; CR `UPDATE`/`DELETE` denial tested in `phase9_notices_rls_initplan.sql`; asserted absent in CI |

Historical migration `20261123195042_scope_notice_visibility_and_inbox_by_college_audience.sql` only added `audience`, dropped `campusone_read_notices` / `notices_select`, and installed earlier versions of `notices_select_scoped` and `campusone_notice_notify` (both superseded by `20261214185433` and `20261216060431`). No test masks missing drops anymore.

> **Action for founder/operator:** Before deploying Task 1, verify whether `campusone_staff_write_notices` currently exists on the live hosted Supabase database (`SELECT policyname, cmd, roles, qual FROM pg_policies WHERE schemaname='public' AND tablename='notices';`).

## 3. Edge Cache Duplication Audit

- `fetchPublicNoticesFromEdge()` and `fetchPublicCalendarFromEdge()` are intentionally **NOT** called alongside `syncNotices()` or `syncAcademicCalendar()` on signed-in syncs, because `syncNotices()` / `syncAcademicCalendar()` require the authoritative scoped origin response for deletions and targeted rows — calling edge in parallel would *duplicate* requests rather than reduce origin egress.
- Authenticated origin egress is instead reduced via:
  1. `campusone_sync_fingerprint` (includes `notices` + new `academic_calendar` key in 1 RPC).
  2. `campusone_notice_manifest_v2` (92 B raw / 101 B gzip zero-change; 16-char prefix deltas on change).
  3. Calendar fingerprint gating (skips unchanged 6 h downloads; refreshes immediately on update).
- The hardened Cloudflare Worker (`campusone-public-cache-worker`) serves strictly public feeds (no auth headers, zero `service_role`, fail-closed allowlists, immediate invalidation from `hnbgu_monitor.py`) for public consumers and future partitioned flows.

## 4. Combined Security & Correctness Test Matrix

| Test | Environment | Status | Notes |
| --- | --- | --- | --- |
| Fresh DB replay (`schema.sql` + CI migrations + Phase 3–9.6, 2× idempotent) | Local PG 15.20 | PASS | `20261220024500` skipped locally (no `pg_cron`); runs in CI `supabase start` |
| Upgraded DB replay (consolidated `notices_select_unified` + hosted `notices_approved_moderator_global_auto_select` + `20261225180000` `SECURITY DEFINER` fingerprint) | Local PG 15.20 (`upgraded_rc`) | PASS | Preserved `has_mod_auto=t`, `has_ctx=t`, `campusone_sync_fingerprint.prosecdef=t`; `20261225160000` skipped due to absent `public.attendance` in `schema.sql` (notice consolidation simulated identically) |
| Legacy policy removal + all 9 roles + missing profile + CR UPDATE/DELETE denial | Local PG 15.20 (fresh + upgraded) | PASS | `phase9_notices_rls_initplan.sql` (re-verified after `v_has_mod_auto` branch check) |
| Attendance parity normalization & idempotent backfill | Local PG 15.20 | PASS | Synthetic repro `missing=0, extra=0, bad_uuid=1, unmarked=1` |
| Legacy `att-...` attendance clear via RPC | Local PG 15.20 | PASS | `total_cnt` dropped to `0` after `state=0` clear |
| Public-feed RPC filtering, column allowlist, `anon` table denial | Local PG 15.20 | PASS | Hidden, private, targeted, manual, and unofficial rows excluded |
| Notice create → edit → hide → delete lifecycle across public RPC & manifest v1/v2 | Local PG 15.20 | PASS | Zero-change `unchanged=true`; edit flips hash; hide/delete disappear immediately |
| Cross-account isolation (compact attendance + `notice_reads_buckets`) | Local PG 15.20 | PASS | Student B sees 0 attendance rows and 0 read receipts from Student A |
| Calendar fingerprint insert + earlier-row date revision | Local PG 15.20 (fresh + upgraded) | PASS | `phase9_6_calendar_fingerprint.sql` |
| Cloudflare Worker allowlist, 304, coalescing, `service_role` rejection, KV failure 503 | Local Node 22 (`node --test`) | PASS (10/10) | `workers/campusone-public-cache/test/cache-worker.test.mjs` |
| Migration stub guard | Local Python 3.12 | PASS | `scripts/check_migration_stubs.py` (27 legacy stubs, 0 new) |
| Python monitor unit tests (incl. `invalidate_public_cache`) | Local / CI `hnbgu-monitor.yml` | Pending CI | Local Python lacks `requests`; `py_compile` passed; CI runs full unittest suite |
| Android Gradle `assembleRelease`, signing/permission audit, `testDebugUnitTest`, API 35 emulator install | GitHub Actions `build.yml` | Pending CI | Cannot run Gradle in agent sandbox; verify checks on RC draft PR |
| Compact attendance parity on **original 500,163-session dataset** | Production/staging dataset | **NOT RUN** | Dataset unavailable in this environment |
| Account switching during active sync & offline recovery on physical Android device | Android device/emulator | **NOT RUN** | Requires live staging backend + interactive device |
| Old APK compatibility against live staging PostgREST | Live staging | **NOT RUN** | Schema-additive & legacy RPCs preserved (`campusone_notice_manifest` v1 untouched; extra `academic_calendar` fp key ignored by old APKs) |
| Live Cloudflare KV cache outage & Supabase fallback | Deployed Worker + KV | **NOT RUN** | Pending KV namespace creation & secrets |
| Live k6 tests (`steady_4k_dau`, `exam_week`, `soak_120m`) | Staging | **NOT RUN** | Script handed over at `benchmarks/phase9_6_k6_handover.js` |

## 5. Capacity Verification (Actual Local HTTP Gzip + PG 15 Metrics)

### Measured payload sizes (PG 15 JSON → local HTTP/1.1 `Content-Encoding: gzip`, level 6, +100 B TLS framing allowance in model)

| Endpoint | Raw JSON | Gzip body | HTTP headers (local) | Wire total (excl. TLS) |
| --- | ---: | ---: | ---: | ---: |
| `campusone_sync_fingerprint` | 257 B | 178 B | 405 B | 583 B |
| `campusone_notice_manifest` v1 (200n unchanged) | 15,010 B | 7,872 B | 406 B | 8,278 B |
| `campusone_notice_manifest_v2` (200n unchanged) | 92 B | 101 B | 405 B | 506 B |
| `campusone_notice_manifest_v2` (200n, 1 new) | 5,013 B | 2,700 B | 406 B | 3,106 B |
| `campusone_get_attendance_snapshot` (120 sessions) | 2,976 B | 318 B | 405 B | 723 B |
| `campusone_get_read_notices` (40 reads) | 2,520 B | 342 B | 405 B | 747 B |
| `campusone_public_notices(100)` | 79,785 B | 2,254 B | 406 B | 2,660 B |
| `campusone_public_academic_calendar(200)` (30 rows) | 15,042 B | 1,543 B | 406 B | 1,949 B |

### Monthly egress at 4,000 DAU (120,000 DAU-days/month)

Includes response headers, TLS framing (+100 B/resp), GoTrue auth refresh estimate (1,800 B), profile/timetable/misc estimate (1,500 B), retries, and 2% full-manifest fallback:

| Scenario | Retry/fallback mult | Decimal GB (`10^9` B) | Binary GiB (`2^30` B) | Notes |
| --- | ---: | ---: | ---: | --- |
| Baseline (pre-Phase 9, v1 manifest, 20 m cal) | 1.08 | **3.060 GB** | **2.850 GiB** | Exceeds 3.0 GB target even at conservative 1.5 checks/day |
| **Phase 9.6 steady (v2 manifest + cal fp, gzip)** | **1.05** | **1.699 GB** | **1.582 GiB** | **~44.5% reduction; well under 3.0 GB/mo target** |
| Phase 9.6 exam-week sustained 30 d (6 fp/d, 3 new/d, 1.5 cal/d) | 1.10 | **3.357 GB** | **3.126 GiB** | Under 5 GB free tier; realistic 1-wk exam burst blends to ~2.1–2.4 GB/mo |
| Phase 9.6 uncompressed worst case (no gzip) | 1.05 | **4.418 GB** | **4.115 GiB** | Confirm live `Content-Encoding: gzip` on staging PostgREST! |

### Local PG 15.20 resource snapshot (50 users, 6,000 attendance sessions, 2,000 read receipts, 200 notices)

- `attendance_bitmaps` (table + indexes): `1,630,208 B` (`1.55 MiB`, ~272 B/session incl. indexes at small row count; amortizes down at scale).
- `notice_reads_buckets` (table + indexes): `270,336 B` (`0.26 MiB`, ~135 B/receipt incl. indexes at 50 users).
- WAL generated by bulk load + reads: `2,383,032 B` (`2.27 MiB`).
- Container steady state: `CPU=0.09%`, `MEM=52.58MiB`, `active connections=6`.
- *Limitation:* Does NOT substitute for live Supabase Nano (512 MB/1 GB RAM, PostgREST pooler, Supavisor, WAL archiver, shared vCPU).

## 6. Remaining Blockers Before Production GO

1. **Original 500,163-session attendance parity check** must run on staging/read-replica with `supabase/scripts/attendance_parity_check.sql` and report `missing=0, extra=0`.
2. **Pre-migration live policy audit** on hosted Supabase (`pg_policies` snapshot for `public.notices`, confirm whether `campusone_staff_write_notices` exists in production, capture `notices_select_unified` verbatim for rollback).
3. **Staging replay of `20261230000000`–`20261230040000`** on real hosted UUID FKs + `EXPLAIN ANALYZE` + `pg_stat_statements` + live `Content-Encoding: gzip` check.
4. **Cloudflare KV namespace provisioning & Worker deploy** (`docs/PHASE9_6_CLOUDFLARE_KV_SETUP.md`), plus setting `PUBLIC_CACHE_URL` and `CACHE_INVALIDATE_KEY`.
5. **Independent k6 staging runs** (`benchmarks/phase9_6_k6_handover.js`: `steady_4k_dau`, `exam_week`, `soak_120m`) monitoring Nano CPU/RAM/WAL/connections.
6. **Physical Android device / release APK validation**: account switching mid-sync, offline recovery, old APK upgrade compatibility, and edge-cache outage fallback.
7. **Admin/manual notice invalidation webhook** (optional follow-up): dashboard edits currently propagate within `PUBLIC_TTL_SECONDS` (300 s).
8. **Founder approval** required before deploying migrations, provisioning KV, enabling compact mode globally, publishing an APK, or merging to `main`.

## 7. Deployment Order (After Approval)

1. Capture pre-change `pg_policies` snapshot on `public.notices` and `campusone_sync_fingerprint` definition.
2. Apply migrations in timestamp order on **staging**, run `phase9_*.sql` tests + `attendance_parity_check.sql`, confirm `EXPLAIN ANALYZE` and live gzip.
3. Deploy `campusone-public-cache-worker` to staging (`docs/PHASE9_6_CLOUDFLARE_KV_SETUP.md`), verify `/health`, `/v1/public/notices`, `/v1/public/calendar`, `304`, and `401` on unauthenticated invalidation.
4. Run k6 `steady_4k_dau`, `exam_week`, and `soak_120m` against staging.
5. Repeat step 2–3 on production with founder sign-off; set `PUBLIC_CACHE_URL` and `CACHE_INVALIDATE_KEY` in GitHub repo settings.
6. Release updated Android APK only after staged rollout check (`COMPACT_SYNC_ENABLED` stays off globally until staged compact gates pass).

## 8. Staged Compact Migration Plan

1. **Stage 0 (Current):** Legacy tables (`attendance_logs`, `notice_reads`) remain authoritative; dual-write triggers active.
2. **Stage 1 (Backfill & Parity):** Run `supabase/scripts/attendance_backfill.sql` in batches during low traffic, then `attendance_parity_check.sql`. Gate: `missing=0, extra=0`.
3. **Stage 2 (Internal/Canary):** Enable `COMPACT_SYNC_ENABLED` only for owner/internal APK builds for 7 days; verify cross-device restore, legacy `att-...` deletes, and note clearing.
4. **Stage 3 (Broad Rollout):** Gradual cohort rollout after zero mismatch reports; keep legacy tables intact for rollback.
5. **Stage 4 (Retention):** Do NOT drop or truncate legacy tables without explicit founder approval and 30+ days of clean parity monitoring.

## 9. Rollback Procedures

- **Task 1 (Notices RLS):** Run captured pre-change `notices_select_unified` snapshot + `supabase/scripts/notices_rls_initplan_rollback.sql` (does NOT reinstate insecure `USING (true)` or `campusone_staff_write_notices` policies).
- **Task 2 (Attendance parity):** Run `supabase/scripts/attendance_rollback.sql`; disable `COMPACT_SYNC_ENABLED` on clients (legacy `attendance_logs` remains intact).
- **Task 3 (Edge cache):** `npx wrangler rollback` or unset `PUBLIC_CACHE_URL`; revoke RPC grants only if disabling public cache completely.
- **Task 4–5 (Android / Manifest v2 / Calendar fp):** Clients automatically fall back to legacy `campusone_notice_manifest` v1 and 6 h calendar cadence when RPC/key is absent; roll back via APK hotfix or unset `PUBLIC_CACHE_URL`.
- **Monitor invalidation:** Unset `CACHE_INVALIDATE_KEY` or `PUBLIC_CACHE_URL` — `hnbgu_monitor.py` skips invalidation without failing ingestion.
