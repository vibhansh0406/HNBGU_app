# Nano database incident: 2026-12-22 IST

## Applied to CampusOne production
Migration `20261221193653_campusone_nano_sync_memory_hotfix.sql` is already recorded in the production migration history. No production restart, data removal, or paid upgrade was performed.

- The live fingerprint RPC attempted to assign a text tombstone digest to jsonb (SQLSTATE 22P02); all four sampled roles failed. The Android consumer accepts only string values. The new invoker RPC returns seven strings; compact per-row digests prevent aggregation of entire raw row payloads while preserving content-change detection. The digest format changes once, so clients may perform one refresh.
- Seven RLS policies now evaluate invariant STABLE permission/role helpers as scalar subqueries, preserving the predicates, policy types and role assignments.
- Public/anon EXECUTE on the fingerprint RPC was removed; authenticated and service_role retain execution. Explicit search_path is pg_catalog. Existing data, RLS and audit history remain intact.

## Verified on live data (one representative profile per role, same section scope)
| Role | Before notice ms | After notice ms | Visible notice count | Fingerprint |
|---|---:|---:|---:|---|
| CR | 60.40 | 12.58 | 2 | 7 strings |
| Moderator | 128.18 | 7.38 | 2 | 7 strings |
| Student | 5.69 | 4.61 | 43 | 7 strings |
| Super Admin | 7.60 | 5.99 | 135 | 7 strings |

The sorted notice ID hashes matched before and after for every sample. Timing is one small, warm/cold-cache-sensitive sample, not a throughput benchmark. This was DB-role testing, not Android/real sign-in or load testing. Other role paths and write operations were not exhaustively tested.

## Future safety gates
1. Keep the existing 4 MB work_mem and zero parallel query workers until measured workload shows otherwise. Check temp spill and query latency before changing further. The historical 22 GB temp writes are cumulative, not disk occupancy.
2. Monitor actual RAM, swap-in/out, memory commitment and connection high-water mark in Database Reports. Avoid additional heavy schema inspection while the instance is under pressure. If sustained commitment remains near limit at idle, pursue Supabase-managed host investigation; do not blindly reduce shared_buffers or terminate internal service sessions.
3. Terminate overlapping scheduled runner executions at the runner rather than killing database service sessions. Batch non-audit Terminus telemetry writes, bound list pagination, and archive operational telemetry only via a tested, approved retention/export workflow. Preserve append-only audit history.
4. Run staged load tests on a non-production database: 25, 50, 100 concurrent users before further scale. Check role-scoped notices/attendance, sync contract, error rate, p95 latency, pool saturation, sustained swap activity and memory commitment. Stop any stage with severe sustained memory pressure or errors. Registered users are not concurrency.
5. Do not claim 4,000 users safe until measured workload passes. If the idle platform footprint remains high despite application optimization, use support/compute-size review; the free Nano's physical RAM is fixed.

## Rollback
The migration adjusts only function definition, privileges and named policy expressions; no table data or schema columns change. If a policy performance regression occurs, restore its pre-migration expression with ALTER POLICY after review. Do not restore the known broken numeric/JSON fingerprint function: use the repository's original invoker string-digest implementation from 20261216060332_sync_fingerprint_tombstones.sql (keeping the fixed execute grants) as the functional fallback.
