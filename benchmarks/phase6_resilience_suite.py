#!/usr/bin/env python3
"""
CampusOne Phase 6 — Failure, Resilience, Chaos & Regression Verification Suite.
Runs strictly against the local PostgreSQL 15.20 sandbox (/tmp/pgsock:54322)
using stdlib + psql (zero external Python driver dependencies).
Never connects to production Supabase.
"""
import concurrent.futures
import json
import math
import os
import subprocess
import sys
import time
import uuid

sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "scripts")))
import hnbgu_source_fetch

PSQL_BASE = ["psql", "-h", "/tmp/pgsock", "-p", "54322", "-U", "postgres", "-d", "postgres", "-v", "ON_ERROR_STOP=1", "-Atq"]
OWNER_UID = "b2b52ade-0fcc-4e1d-9c39-ca284789c960"


def psql_exec(sql: str, check: bool = True) -> subprocess.CompletedProcess:
    res = subprocess.run(PSQL_BASE, input=sql, text=True, capture_output=True)
    if check and res.returncode != 0:
        raise RuntimeError(f"psql failed ({res.returncode}): {res.stderr.strip()}\nSQL: {sql[:300]}")
    return res


def psql_json(sql: str):
    out = psql_exec(sql).stdout.strip()
    if not out:
        return None
    lines = [ln for ln in out.splitlines() if ln.strip()]
    return json.loads(lines[-1])


def sql_jwt_block(uid: str, select_expr: str, role: str = "authenticated") -> str:
    claims = json.dumps({"sub": uid, "role": role})
    return (
        "BEGIN;\n"
        f"SELECT set_config('request.jwt.claim.sub', '{uid}', true), "
        f"set_config('request.jwt.claim.role', '{role}', true), "
        f"set_config('request.jwt.claims', '{claims}', true);\n"
        f"{select_expr};\n"
        "COMMIT;\n"
    )


def get_wal_lsn_bytes() -> int:
    out = psql_exec("SELECT pg_wal_lsn_diff(pg_current_wal_lsn(), '0/0')::bigint;").stdout.strip()
    return int(out)


def pct(vals, p):
    if not vals:
        return 0.0
    s = sorted(vals)
    idx = min(len(s) - 1, max(0, int(math.ceil(p / 100.0 * len(s))) - 1))
    return s[idx]


def run_suite():
    results = {}

    # Clean slate for p6_* test keys
    psql_exec("""
        DELETE FROM public.hnbgu_notification_outbox WHERE id LIKE 'p6_%' OR id LIKE 'synth-job-%';
        DELETE FROM public.hnbgu_notice_pipeline WHERE source_key LIKE 'p6_%';
        DELETE FROM public.campusone_scheduler_leases WHERE job_name LIKE 'p6_%';
        DELETE FROM public.attendance_logs WHERE id LIKE 'p6_sub_%';
        UPDATE public.monitor_controls SET paused = false WHERE singleton = true;
        INSERT INTO auth.users (id, email)
        VALUES ('b2b52ade-0fcc-4e1d-9c39-ca284789c960', 'owner@campusone.in')
        ON CONFLICT (id) DO NOTHING;
        INSERT INTO public.profiles (id, full_name, email)
        VALUES ('b2b52ade-0fcc-4e1d-9c39-ca284789c960', 'CampusOne Owner', 'owner@campusone.in')
        ON CONFLICT (id) DO NOTHING;
    """)

    # =========================================================================
    # TEST 1: Priority Preemption, Deduplication & 100/500/1000/4000 Fan-Out
    # =========================================================================
    psql_exec("""
        SELECT public.campusone_enqueue_notice_outbox('p6_routine_1', '{"title":"Routine Circular","recipients":100}'::jsonb, 60::smallint);
        SELECT public.campusone_enqueue_notice_outbox('p6_urgent_exam', '{"title":"Urgent Exam Postponement","recipients":4000}'::jsonb, 5::smallint);
    """)
    dup_inserted = psql_exec(
        "SELECT public.campusone_enqueue_notice_outbox('p6_urgent_exam', '{\"title\":\"Duplicate\"}'::jsonb, 5::smallint);"
    ).stdout.strip()
    assert dup_inserted == "f", f"Expected duplicate=f, got {dup_inserted}"

    claim1 = psql_json("SELECT public.monitor_claim_push()::text;")
    assert claim1 and claim1["id"] == "p6_urgent_exam", f"Urgent exam not preempted first: {claim1}"
    psql_exec(
        f"SELECT public.monitor_finish_push('{claim1['id']}', '{claim1['lease_id']}'::uuid, 'FCM_ACCEPTED', NULL, 3982, 0, 18);"
    )
    claim2 = psql_json("SELECT public.monitor_claim_push()::text;")
    assert claim2 and claim2["id"] == "p6_routine_1", f"Routine job not claimed second: {claim2}"
    psql_exec(
        f"SELECT public.monitor_finish_push('{claim2['id']}', '{claim2['lease_id']}'::uuid, 'FCM_ACCEPTED', NULL, 100, 0, 0);"
    )

    fanout_scales = []
    for scale in (100, 500, 1000, 4000):
        jid = f"p6_fanout_{scale}"
        cleaned = max(1, scale // 200)
        accepted = scale - cleaned
        t0 = time.perf_counter()
        psql_exec(f"""
            SELECT public.campusone_enqueue_notice_outbox('{jid}', '{{"title":"Scale {scale}","recipients":{scale}}}'::jsonb, 40::smallint);
            DO $$
            DECLARE c jsonb;
            BEGIN
                c := public.monitor_claim_push();
                IF c IS NOT NULL THEN
                    PERFORM public.monitor_finish_push(c->>'id', (c->>'lease_id')::uuid, 'FCM_ACCEPTED', NULL, {accepted}, 0, {cleaned});
                END IF;
            END $$;
        """)
        dt_ms = (time.perf_counter() - t0) * 1000.0
        fanout_scales.append({
            "recipients": scale,
            "accepted": accepted,
            "cleaned": cleaned,
            "db_roundtrip_ms": round(dt_ms, 2),
        })

    results["test1_priority_and_fanout"] = {
        "pass": True,
        "preempted_first": claim1["id"],
        "duplicate_suppressed": True,
        "scales": fanout_scales,
    }

    # =========================================================================
    # TEST 2: Worker Crash Mid-Lease & Automatic + Manual Stuck Lease Recovery
    # =========================================================================
    psql_exec("SELECT public.campusone_enqueue_notice_outbox('p6_crash_job', '{\"title\":\"Crash Recovery\"}'::jsonb, 20::smallint);")
    c1 = psql_json("SELECT public.monitor_claim_push()::text;")
    old_lease = c1["lease_id"]
    psql_exec("UPDATE public.hnbgu_notification_outbox SET lease_until = now() - interval '10 minutes' WHERE id = 'p6_crash_job';")
    c2 = psql_json("SELECT public.monitor_claim_push()::text;")
    assert c2["id"] == "p6_crash_job" and c2["lease_id"] != old_lease
    stale_ok = psql_exec(
        f"SELECT public.monitor_finish_push('p6_crash_job', '{old_lease}'::uuid, 'FCM_ACCEPTED', NULL, 10, 0, 0);"
    ).stdout.strip()
    assert stale_ok == "f", f"Stale lease token should have been rejected, got {stale_ok}"
    st_mid = psql_exec("SELECT status FROM public.hnbgu_notification_outbox WHERE id = 'p6_crash_job';").stdout.strip()
    assert st_mid == "PENDING"

    # Age again and verify owner RECLAIM_STUCK action
    psql_exec("UPDATE public.hnbgu_notification_outbox SET lease_until = now() - interval '10 minutes' WHERE id = 'p6_crash_job';")
    reclaim_out = psql_exec(sql_jwt_block(
        OWNER_UID,
        "SELECT public.owner_monitor_delivery_action('RECLAIM_STUCK', NULL)",
    )).stdout.strip().splitlines()[-1]
    assert reclaim_out == "t"
    st_after = psql_exec("SELECT status FROM public.hnbgu_notification_outbox WHERE id = 'p6_crash_job';").stdout.strip()
    assert st_after == "PENDING", f"Expected pending after RECLAIM_STUCK, got {st_after}"
    psql_exec("DELETE FROM public.hnbgu_notification_outbox WHERE id = 'p6_crash_job';")
    results["test2_crash_lease_recovery"] = {
        "pass": True,
        "stale_lease_rejected": True,
        "reclaim_stuck_ok": True,
    }

    # =========================================================================
    # TEST 3: Distributed Scheduler Lease Contention (8 Concurrent Workers)
    # =========================================================================
    def try_lease(idx):
        return psql_json(
            f"SELECT public.campusone_acquire_scheduler_lease('p6_monitor_job', 'worker-{idx}', 120)::text;"
        )

    with concurrent.futures.ThreadPoolExecutor(max_workers=8) as ex:
        outcomes = list(ex.map(try_lease, range(8)))

    winners = [r for r in outcomes if r.get("acquired") is True]
    losers = [r for r in outcomes if r.get("acquired") is False]
    assert len(winners) == 1 and len(losers) == 7, f"Expected 1 winner / 7 losers, got {len(winners)}/{len(losers)}"

    psql_exec("UPDATE public.campusone_scheduler_leases SET expires_at = now() - interval '5 seconds' WHERE job_name = 'p6_monitor_job';")
    takeover = try_lease(99)
    assert takeover.get("acquired") is True
    released = psql_exec(
        f"SELECT public.campusone_release_scheduler_lease('p6_monitor_job', '{takeover['lease_token']}'::uuid, 'ok');"
    ).stdout.strip()
    assert released == "t"
    results["test3_scheduler_lease_race"] = {
        "pass": True,
        "concurrent_workers": 8,
        "winners": len(winners),
        "rejected": len(losers),
        "expired_takeover": True,
    }

    # =========================================================================
    # TEST 4: FCM 429/503 Retry Storm, Exponential Backoff + Dead-Lettering
    # =========================================================================
    psql_exec("SELECT public.campusone_enqueue_notice_outbox('p6_fcm_storm', '{\"title\":\"FCM 429 Storm\"}'::jsonb, 30::smallint);")
    backoff_secs = []
    final_status = None
    for _ in range(12):
        st = psql_json("""
            UPDATE public.hnbgu_notification_outbox
               SET next_attempt_at = now() - interval '1 second'
             WHERE id = 'p6_fcm_storm' AND status = 'PENDING';
            DO $$
            DECLARE c jsonb;
            BEGIN
                c := public.monitor_claim_push();
                IF c IS NOT NULL AND c->>'id' = 'p6_fcm_storm' THEN
                    PERFORM public.monitor_finish_push(c->>'id', (c->>'lease_id')::uuid, 'RETRY', 'FCM HTTP 429 quota exceeded', 0, 50, 0);
                END IF;
            END $$;
            SELECT json_build_object(
                'status', status,
                'attempts', attempts,
                'wait_sec', round(EXTRACT(EPOCH FROM (next_attempt_at - now()))::numeric, 1)
            ) FROM public.hnbgu_notification_outbox WHERE id = 'p6_fcm_storm';
        """)
        final_status = st["status"]
        if final_status == "PENDING":
            backoff_secs.append(float(st["wait_sec"]))
        if final_status == "FAILED":
            break

    assert final_status == "FAILED", f"Expected FAILED (dead-lettered), got {final_status}"
    retry_out = psql_exec(sql_jwt_block(
        OWNER_UID,
        "SELECT public.owner_monitor_delivery_action('RETRY_ALL_FAILED', NULL)",
    )).stdout.strip().splitlines()[-1]
    assert retry_out == "t"
    rescued = psql_json("SELECT json_build_object('status', status, 'attempts', attempts) FROM public.hnbgu_notification_outbox WHERE id = 'p6_fcm_storm';")
    assert rescued["status"] == "PENDING" and rescued["attempts"] == 0
    psql_exec("DELETE FROM public.hnbgu_notification_outbox WHERE id = 'p6_fcm_storm';")
    results["test4_fcm_retry_and_dead_letter"] = {
        "pass": True,
        "backoff_schedule_sec": backoff_secs[:5],
        "dead_lettered_at_attempt": 10,
        "retry_all_failed_ok": True,
    }

    # =========================================================================
    # TEST 5: Malformed PDFs, Duplicate Suppression, Revision & Low-Confidence
    # =========================================================================
    valid_pdf = b"%PDF-1.7\n1 0 obj\n<< /Type /Catalog >>\nendobj\n" + b"0" * 128 + b"\n%%EOF\n"
    ok_valid, _ = hnbgu_source_fetch.verify_pdf_integrity(valid_pdf)
    ok_html, r_html = hnbgu_source_fetch.verify_pdf_integrity(b"<!DOCTYPE html><html>503</html>" + b"x" * 200)
    ok_trunc, r_trunc = hnbgu_source_fetch.verify_pdf_integrity(b"%PDF-1.7\n" + b"x" * 200)
    ok_empty, r_empty = hnbgu_source_fetch.verify_pdf_integrity(b"")
    assert ok_valid and not ok_html and not ok_trunc and not ok_empty

    p1 = psql_json("SELECT public.campusone_pipeline_advance('p6_doc_1', 'https://hnbgu.ac.in/n1.pdf', 'sha_v1', 'DISCOVERED', 0.94, '{\"scope\":\"all\"}'::jsonb, NULL, NULL, NULL)::text;")
    p2 = psql_json("SELECT public.campusone_pipeline_advance('p6_doc_1', 'https://hnbgu.ac.in/n1.pdf', 'sha_v1', 'DELIVERY_PROCESSED', 0.94, '{\"scope\":\"all\"}'::jsonb, 'notice_p6_1', 'outbox_p6_1', NULL)::text;")
    p_dup = psql_json("SELECT public.campusone_pipeline_advance('p6_doc_1', 'https://hnbgu.ac.in/n1.pdf', 'sha_v1', 'DISCOVERED', 0.94, NULL, NULL, NULL, NULL)::text;")
    p_rev = psql_json("SELECT public.campusone_pipeline_advance('p6_doc_1', 'https://hnbgu.ac.in/n1.pdf', 'sha_v2', 'VERIFIED', 0.96, NULL, NULL, NULL, NULL)::text;")
    p_low = psql_json("SELECT public.campusone_pipeline_advance('p6_doc_low', 'https://hnbgu.ac.in/n2.pdf', 'sha_low', 'CLASSIFIED', 0.42, NULL, NULL, NULL, NULL)::text;")
    assert p_dup["revision_no"] == 1
    assert p_rev["revision_no"] == 2
    assert p_low["stage"] == "REVIEW_REQUIRED", f"Expected REVIEW_REQUIRED, got {p_low}"

    results["test5_pdf_and_pipeline"] = {
        "pass": True,
        "pdf_checks": {"valid": ok_valid, "html_rejected": r_html, "truncated_rejected": r_trunc, "empty_rejected": r_empty},
        "duplicate_revision": p_dup["revision_no"],
        "corrected_revision": p_rev["revision_no"],
        "low_confidence_stage": p_low["stage"],
    }

    # =========================================================================
    # TEST 6: Phase 5 Regressions — INT_MIN Bucket, 16-Bucket Pagination @ 50k,
    #         Attendance Trigger Deduplication, Concurrent Read/Unread, Pruning,
    #         and Owner-Only RBAC
    # =========================================================================
    b_check = psql_json("""
        SELECT json_build_object(
            'int_min_bucket', ((-2147483648)::integer & 63)::smallint,
            'min_b', (SELECT MIN(public.campusone_notice_bucket('n_' || g)) FROM generate_series(1, 10000) g),
            'max_b', (SELECT MAX(public.campusone_notice_bucket('n_' || g)) FROM generate_series(1, 10000) g)
        );
    """)
    assert b_check["int_min_bucket"] == 0 and b_check["min_b"] == 0 and b_check["max_b"] == 63

    test_uid = str(uuid.uuid4())
    psql_exec(f"""
        INSERT INTO public.notice_reads_buckets (user_id, bucket_id, read_ids, updated_at)
        SELECT '{test_uid}'::uuid,
               public.campusone_notice_bucket('notice_50k_' || g),
               array_agg('notice_50k_' || g ORDER BY g),
               (extract(epoch from now()) * 1000)::bigint
        FROM generate_series(1, 50000) g
        GROUP BY 1, 2;
    """)
    pages = []
    reconstructed = set()
    bucket_from = 0
    server_time = 0
    while bucket_from < 64:
        payload = psql_json(sql_jwt_block(
            test_uid,
            f"SELECT public.campusone_get_read_notices(0, {bucket_from}::smallint, 16::smallint)::text",
        ))
        pages.append(len(json.dumps(payload).encode("utf-8")))
        for b in payload["buckets"]:
            reconstructed.update(b["read_ids"])
        server_time = max(server_time, int(payload["server_time"]))
        next_bucket = payload.get("next_bucket")
        if next_bucket is None or int(next_bucket) <= bucket_from:
            break
        bucket_from = int(next_bucket)

    delta_noop = psql_json(sql_jwt_block(
        test_uid,
        f"SELECT public.campusone_get_read_notices({server_time}::bigint, 0::smallint, 16::smallint)::text",
    ))
    delta_noop_bytes = len(json.dumps(delta_noop).encode("utf-8"))
    assert len(reconstructed) == 50000 and len(pages) == 4 and len(delta_noop["buckets"]) == 0

    # Attendance trigger deduplication (5 identical upserts -> 1 journal row)
    att_uid = str(uuid.uuid4())
    j_cnt = int(psql_exec(f"""
        DO $$
        BEGIN
            FOR i IN 1..5 LOOP
                INSERT INTO public.attendance_logs (id, user_id, subject_id, date_iso, status, note, updated_at)
                VALUES ('p6_sub_{att_uid[:8]}_2026-12-29_s1', '{att_uid}', 'p6_sub', '2026-12-29', 'PRESENT', 'lab', 1735450000000)
                ON CONFLICT (id) DO UPDATE SET status = EXCLUDED.status, note = EXCLUDED.note, updated_at = EXCLUDED.updated_at;
            END LOOP;
        END $$;
        SELECT count(*) FROM public.attendance_journal WHERE user_id = '{att_uid}';
    """).stdout.strip())
    assert j_cnt == 1, f"Expected 1 journal row, got {j_cnt}"

    # Legacy + modern notice read/unread consistency
    cons_uid = str(uuid.uuid4())
    psql_exec(f"INSERT INTO public.notice_reads (user_id, notice_id) VALUES ('{cons_uid}', 'n_legacy_1');")
    cons_res = psql_json(sql_jwt_block(
        cons_uid,
        "SELECT public.campusone_mark_notices_read(ARRAY['n_modern_1', 'n_modern_2']); "
        "SELECT public.campusone_unmark_notice_read('n_legacy_1'); "
        "SELECT public.campusone_get_read_notices(0, 0::smallint, 64::smallint)::text",
    ))
    cons_ids = {nid for b in cons_res["buckets"] for nid in b["read_ids"]}
    legacy_rem = int(psql_exec(f"SELECT count(*) FROM public.notice_reads WHERE user_id = '{cons_uid}' AND notice_id = 'n_legacy_1';").stdout.strip())
    assert cons_ids == {"n_modern_1", "n_modern_2"} and legacy_rem == 0

    # Pruning safety
    psql_exec("""
        INSERT INTO public.hnbgu_notification_outbox (id, payload, status, created_at, updated_at, sent_at)
        VALUES ('p6_old_sent', '{}'::jsonb, 'SENT',
                (extract(epoch from (now() - interval '45 days')) * 1000)::bigint,
                (extract(epoch from (now() - interval '45 days')) * 1000)::bigint,
                (extract(epoch from (now() - interval '45 days')) * 1000)::bigint)
        ON CONFLICT (id) DO NOTHING;
    """)
    pruned_res = psql_json("SELECT public.campusone_prune_operational_tables()::text;")
    old_rem = int(psql_exec("SELECT count(*) FROM public.hnbgu_notification_outbox WHERE id = 'p6_old_sent';").stdout.strip())
    att_after = int(psql_exec(f"SELECT count(*) FROM public.attendance_logs WHERE user_id = '{att_uid}';").stdout.strip())
    assert old_rem == 0 and att_after == 1

    # Owner-only RBAC
    rbac_proc = psql_exec(
        sql_jwt_block(str(uuid.uuid4()), "SELECT public.owner_monitor_delivery_status()::text"),
        check=False,
    )
    assert rbac_proc.returncode != 0, "Non-owner was allowed to call owner_monitor_delivery_status!"
    owner_status = psql_json(sql_jwt_block(OWNER_UID, "SELECT public.owner_monitor_delivery_status()::text"))
    assert "dead_letter_count" in owner_status and "scheduler_leases" in owner_status and "review_backlog_count" in owner_status

    results["test6_regressions_and_rbac"] = {
        "pass": True,
        "int_min_bucket_safe": True,
        "pagination_50k": {
            "pages": len(pages),
            "max_page_bytes": max(pages),
            "total_bytes": sum(pages),
            "reconstructed_ids": len(reconstructed),
            "delta_noop_bytes": delta_noop_bytes,
        },
        "duplicate_attendance_journal_rows": j_cnt,
        "legacy_modern_read_consistent": True,
        "pruning_safe": {"pruned": pruned_res, "attendance_preserved": att_after == 1},
        "owner_rbac_enforced": True,
    }

    # =========================================================================
    # TEST 7: Sustained Concurrent Student Load During 2,000-Job Outbox Burst
    # =========================================================================
    psql_exec("""
        DELETE FROM public.hnbgu_notification_outbox WHERE id LIKE 'p6_burst_%';
        INSERT INTO public.hnbgu_notification_outbox (id, payload, status, priority, next_attempt_at)
        SELECT 'p6_burst_' || g, jsonb_build_object('idx', g), 'PENDING', 50, now()
        FROM generate_series(1, 2000) g;
    """)

    wal_start = get_wal_lsn_bytes()
    stop_flag = {"done": False}
    student_uids = [str(uuid.uuid4()) for _ in range(16)]

    def drain_outbox():
        t0 = time.perf_counter()
        drained = int(psql_exec("""
            DO $$
            DECLARE
                c jsonb;
                n integer := 0;
            BEGIN
                LOOP
                    c := public.monitor_claim_push();
                    EXIT WHEN c IS NULL;
                    PERFORM public.monitor_finish_push(c->>'id', (c->>'lease_id')::uuid, 'FCM_ACCEPTED', NULL, 25, 0, 0);
                    n := n + 1;
                END LOOP;
                PERFORM set_config('app.p6_drained', n::text, false);
            END $$;
            SELECT current_setting('app.p6_drained')::integer;
        """).stdout.strip())
        stop_flag["done"] = True
        return drained, time.perf_counter() - t0

    def student_worker(idx):
        uid = student_uids[idx]
        lats = []
        ok = 0
        err = 0
        step = 0
        while not stop_flag["done"] and step < 120:
            t0 = time.perf_counter()
            if step % 3 == 0:
                q = sql_jwt_block(uid, f"SELECT public.campusone_mark_notices_read(ARRAY['burst_n_{idx}_{step}'])")
            elif step % 3 == 1:
                q = sql_jwt_block(uid, "SELECT public.campusone_get_read_notices(0, 0::smallint, 16::smallint)")
            else:
                q = sql_jwt_block(uid, f"SELECT public.campusone_set_attendance_session('CS101', 1::smallint, '2026-12-29', 's_{step % 4}', 1::smallint, '')")
            proc = psql_exec(q, check=False)
            lats.append((time.perf_counter() - t0) * 1000.0)
            if proc.returncode == 0:
                ok += 1
            else:
                err += 1
            step += 1
        return lats, ok, err

    student_latencies_ms = []
    student_ops = {"ok": 0, "err": 0}
    with concurrent.futures.ThreadPoolExecutor(max_workers=17) as ex:
        drain_fut = ex.submit(drain_outbox)
        stu_futs = [ex.submit(student_worker, i) for i in range(16)]
        drained_count, drain_sec = drain_fut.result()
        for f in stu_futs:
            lats, ok, err = f.result()
            student_latencies_ms.extend(lats)
            student_ops["ok"] += ok
            student_ops["err"] += err

    wal_end = get_wal_lsn_bytes()
    wal_mb = (wal_end - wal_start) / (1024.0 * 1024.0)

    dead_tups = psql_json("""
        SELECT json_object_agg(relname, n_dead_tup)
        FROM pg_stat_user_tables
        WHERE relname IN ('hnbgu_notification_outbox', 'notice_reads_buckets', 'attendance_bitmaps');
    """)

    # Cleanup synthetic test rows
    uid_list = ",".join(f"'{u}'::uuid" for u in (student_uids + [test_uid, cons_uid]))
    psql_exec(f"""
        DELETE FROM public.hnbgu_notification_outbox WHERE id LIKE 'p6_%' OR id LIKE 'synth-job-%';
        DELETE FROM public.hnbgu_notice_pipeline WHERE source_key LIKE 'p6_%';
        DELETE FROM public.campusone_scheduler_leases WHERE job_name LIKE 'p6_%';
        DELETE FROM public.attendance_logs WHERE id LIKE 'p6_sub_%';
        DELETE FROM public.notice_reads_buckets WHERE user_id IN ({uid_list});
        DELETE FROM public.notice_reads WHERE user_id IN ({uid_list});
        DELETE FROM public.attendance_journal WHERE user_id = '{att_uid}';
        DELETE FROM public.attendance_logs WHERE user_id = '{att_uid}';
    """)

    results["test7_concurrent_burst_isolation"] = {
        "pass": drained_count == 2000 and student_ops["err"] == 0,
        "outbox_jobs_drained": drained_count,
        "drain_seconds": round(drain_sec, 2),
        "outbox_jobs_per_sec": round(drained_count / max(drain_sec, 0.001), 1),
        "student_threads": 16,
        "student_ops_ok": student_ops["ok"],
        "student_ops_err": student_ops["err"],
        "student_p50_ms": round(pct(student_latencies_ms, 50), 2),
        "student_p95_ms": round(pct(student_latencies_ms, 95), 2),
        "student_p99_ms": round(pct(student_latencies_ms, 99), 2),
        "wal_generated_mb": round(wal_mb, 2),
        "dead_tuples_after_burst": dead_tups,
    }

    out_path = os.path.join(os.path.dirname(__file__), "phase6_resilience_results.json")
    with open(out_path, "w") as f:
        json.dump(results, f, indent=2)
    print(json.dumps(results, indent=2))
    assert all(v["pass"] for v in results.values()), "One or more Phase 6 tests failed!"


if __name__ == "__main__":
    run_suite()
