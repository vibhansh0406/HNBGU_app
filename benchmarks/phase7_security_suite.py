#!/usr/bin/env python3
"""
CampusOne Phase 7 — Comprehensive Security, RBAC, Abuse & Regression Suite.
Runs strictly against local PostgreSQL 15.20 (/tmp/pgsock:54322).
Never connects to production Supabase.
"""
import json
import math
import os
import subprocess
import time
import uuid

PSQL_BASE = ["psql", "-h", "/tmp/pgsock", "-p", "54322", "-U", "postgres", "-d", "postgres", "-v", "ON_ERROR_STOP=1", "-Atq"]
OWNER_UID = "b2b52ade-0fcc-4e1d-9c39-ca284789c960"
STUDENT_A = str(uuid.uuid4())
STUDENT_B = str(uuid.uuid4())
SUSPENDED_U = str(uuid.uuid4())


def psql_exec(sql: str, check: bool = True) -> subprocess.CompletedProcess:
    res = subprocess.run(PSQL_BASE, input=sql, text=True, capture_output=True)
    if check and res.returncode != 0:
        raise RuntimeError(f"psql failed ({res.returncode}): {res.stderr.strip()}\nSQL: {sql[:300]}")
    return res


def as_role(pg_role: str, uid: str | None, stmt: str, check: bool = False) -> subprocess.CompletedProcess:
    if uid:
        claims = json.dumps({"sub": uid, "role": pg_role})
        setup = (
            f"SELECT set_config('request.jwt.claim.sub', '{uid}', true), "
            f"set_config('request.jwt.claim.role', '{pg_role}', true), "
            f"set_config('request.jwt.claims', '{claims}', true);\n"
        )
    else:
        setup = "SELECT set_config('request.jwt.claim.sub', '', true), set_config('request.jwt.claim.role', 'anon', true);\n"
    sql = f"BEGIN;\nSET LOCAL ROLE {pg_role};\n{setup}{stmt};\nCOMMIT;\n"
    return psql_exec(sql, check=check)


def pct(vals, p):
    s = sorted(vals)
    return s[min(len(s) - 1, max(0, int(math.ceil(p / 100.0 * len(s))) - 1))]


def run_suite():
    report = {"rbac_matrix": [], "abuse_tests": {}, "privilege_audit": {}, "perf_overhead": {}}

    # Seed synthetic users (STUDENT_A, STUDENT_B, SUSPENDED_U, OWNER)
    psql_exec(f"""
        INSERT INTO auth.users (id, email) VALUES
          ('{OWNER_UID}', 'owner@campusone.in'),
          ('{STUDENT_A}', 'student_a@test.local'),
          ('{STUDENT_B}', 'student_b@test.local'),
          ('{SUSPENDED_U}', 'suspended@test.local')
        ON CONFLICT (id) DO NOTHING;

        INSERT INTO public.profiles (id, full_name, email) VALUES
          ('{OWNER_UID}', 'Owner', 'owner@campusone.in'),
          ('{STUDENT_A}', 'Student A', 'student_a@test.local'),
          ('{STUDENT_B}', 'Student B', 'student_b@test.local'),
          ('{SUSPENDED_U}', 'Suspended User', 'suspended@test.local')
        ON CONFLICT (id) DO NOTHING;

        -- Temporarily bypass metadata guard strictly as local superuser to set suspended flag
        ALTER TABLE public.profiles DISABLE TRIGGER USER;
        UPDATE public.profiles SET is_suspended = true WHERE id = '{SUSPENDED_U}';
        UPDATE public.profiles SET is_suspended = false WHERE id IN ('{OWNER_UID}', '{STUDENT_A}', '{STUDENT_B}');
        ALTER TABLE public.profiles ENABLE TRIGGER USER;
    """)

    # Seed Student B private attendance row
    r_seed = as_role("authenticated", STUDENT_B, "SELECT public.campusone_set_attendance_slot(1::smallint, 262::smallint, 0::smallint, 2::smallint, 'private_note')")
    assert r_seed.returncode == 0, r_seed.stderr

    # 1. Privilege audit in pg_proc
    priv_out = psql_exec("""
        SELECT json_build_object(
            'recover_owner_anon_exec', has_function_privilege('anon', 'public.campusone_recover_owner_admin()'::regprocedure, 'EXECUTE'),
            'recover_owner_pub_exec', has_function_privilege('public', 'public.campusone_recover_owner_admin()'::regprocedure, 'EXECUTE'),
            'trg_att_auth_exec', has_function_privilege('authenticated', 'public.campusone_trg_mirror_attendance_log()'::regprocedure, 'EXECUTE'),
            'trg_read_auth_exec', has_function_privilege('authenticated', 'public.campusone_trg_mirror_notice_read()'::regprocedure, 'EXECUTE'),
            'tables_without_rls', (SELECT count(*) FROM pg_class c JOIN pg_namespace n ON n.oid=c.relnamespace WHERE n.nspname='public' AND c.relkind='r' AND NOT relrowsecurity)
        );
    """).stdout.strip()
    priv = json.loads(priv_out)
    assert priv == {
        "recover_owner_anon_exec": False,
        "recover_owner_pub_exec": False,
        "trg_att_auth_exec": False,
        "trg_read_auth_exec": False,
        "tables_without_rls": 0,
    }, f"Privilege audit failed: {priv}"
    report["privilege_audit"] = {"pass": True, **priv}

    # 2. RBAC Matrix Checks
    def check_case(name, role, uid, sql, expect_allowed):
        res = as_role(role, uid, sql)
        if expect_allowed:
            passed = res.returncode == 0
        else:
            # Either SQL error OR explicit ok:false / 0 rows affected on cross-tenant SELECT
            passed = res.returncode != 0 or '"ok": false' in res.stdout or '"ok":false' in res.stdout
        report["rbac_matrix"].append({"case": name, "role": role, "expect_allowed": expect_allowed, "pass": passed})
        assert passed, f"RBAC case failed: {name} rc={res.returncode} out={res.stdout} err={res.stderr}"

    check_case("anon_recover_owner_admin", "anon", None, "SELECT public.campusone_recover_owner_admin()", False)
    check_case("student_recover_owner_admin", "authenticated", STUDENT_A, "SELECT public.campusone_recover_owner_admin()", False)
    check_case("anon_mark_notices_read", "anon", None, "SELECT public.campusone_mark_notices_read(ARRAY['n1'])", False)
    check_case("anon_set_attendance_slot", "anon", None, "SELECT public.campusone_set_attendance_slot(1::smallint,262::smallint,0::smallint,2::smallint,'')", False)
    check_case("student_owner_delivery_status", "authenticated", STUDENT_A, "SELECT public.owner_monitor_delivery_status()", False)
    check_case("student_owner_delivery_action", "authenticated", STUDENT_A, "SELECT public.owner_monitor_delivery_action('RECLAIM_STUCK', NULL)", False)
    check_case("student_acquire_scheduler_lease", "authenticated", STUDENT_A, "SELECT public.campusone_acquire_scheduler_lease('x','y',60)", False)
    check_case("student_enqueue_outbox", "authenticated", STUDENT_A, "SELECT public.campusone_enqueue_notice_outbox('evil','{}'::jsonb,1::smallint)", False)
    check_case("student_claim_push", "authenticated", STUDENT_A, "SELECT public.monitor_claim_push()", False)
    check_case("student_pipeline_advance", "authenticated", STUDENT_A, "SELECT public.campusone_pipeline_advance('x','u','h','PUBLISHED',1.0,NULL,NULL,NULL,NULL)", False)
    check_case("student_prune_ops", "authenticated", STUDENT_A, "SELECT public.campusone_prune_operational_tables()", False)
    check_case("suspended_set_attendance_slot", "authenticated", SUSPENDED_U, "SELECT public.campusone_set_attendance_slot(1::smallint,262::smallint,0::smallint,2::smallint,'')", False)
    check_case("suspended_mark_notices_read", "authenticated", SUSPENDED_U, "SELECT public.campusone_mark_notices_read(ARRAY['n1'])", False)
    check_case("suspended_set_attendance_batch", "authenticated", SUSPENDED_U, "SELECT public.campusone_set_attendance_batch('[{\"subject_id\":\"CS101\",\"date_iso\":\"2026-12-29\",\"state\":2}]'::jsonb)", False)
    check_case("student_a_permitted_attendance_slot", "authenticated", STUDENT_A, "SELECT public.campusone_set_attendance_slot(1::smallint,262::smallint,0::smallint,2::smallint,'ok')", True)
    check_case("student_a_permitted_mark_read", "authenticated", STUDENT_A, "SELECT public.campusone_mark_notices_read(ARRAY['p7_n1'])", True)
    check_case("owner_permitted_delivery_status", "authenticated", OWNER_UID, "SELECT public.owner_monitor_delivery_status()", True)

    # Cross-student horizontal isolation check (Student A querying Student B's row must return 0 rows)
    cross_res = as_role("authenticated", STUDENT_A, f"SELECT count(*) FROM public.attendance_bitmaps WHERE user_id = '{STUDENT_B}'")
    assert cross_res.returncode == 0 and cross_res.stdout.strip().splitlines()[-1] == "0", f"Cross-student leak: {cross_res.stdout}"
    report["rbac_matrix"].append({"case": "student_a_cannot_read_student_b_attendance", "role": "authenticated", "expect_allowed": False, "pass": True})

    # 3. Abuse & Input Validation Tests
    # 3a: Oversized attendance batch (201 entries)
    big_batch = json.dumps([{"subject_id": "CS101", "date_iso": "2026-12-29", "slot_id": f"s{i}", "state": 2} for i in range(201)])
    r_big_att = as_role("authenticated", STUDENT_A, f"SELECT public.campusone_set_attendance_batch('{big_batch}'::jsonb)")
    assert r_big_att.returncode != 0 and "200" in r_big_att.stderr

    # 3b: Invalid slot_idx / state / subject_idx
    r_bad_slot = as_role("authenticated", STUDENT_A, "SELECT public.campusone_set_attendance_slot(1::smallint,262::smallint,1024::smallint,2::smallint,'')")
    r_bad_state = as_role("authenticated", STUDENT_A, "SELECT public.campusone_set_attendance_slot(1::smallint,262::smallint,0::smallint,4::smallint,'')")
    r_bad_subj = as_role("authenticated", STUDENT_A, "SELECT public.campusone_set_attendance_slot(-1::smallint,262::smallint,0::smallint,2::smallint,'')")
    assert r_bad_slot.returncode != 0 and r_bad_state.returncode != 0 and r_bad_subj.returncode != 0

    # 3c: Oversized notice read array (501 IDs) & oversized notice ID (300 chars)
    big_reads = ",".join(f"'id_{i}'" for i in range(501))
    r_big_reads = as_role("authenticated", STUDENT_A, f"SELECT public.campusone_mark_notices_read(ARRAY[{big_reads}])")
    assert r_big_reads.returncode != 0 and "500" in r_big_reads.stderr

    long_id = "x" * 300
    r_long_id = as_role("authenticated", STUDENT_A, f"SELECT public.campusone_unmark_notice_read('{long_id}')")
    assert r_long_id.returncode != 0 and "256" in r_long_id.stderr

    # 3d: SQL injection payload in notice_id stored literally
    sqli_id = "n_safe'; DROP TABLE public.notices; --"
    r_sqli = as_role("authenticated", STUDENT_A, f"SELECT public.campusone_mark_notices_read(ARRAY[$sqli${sqli_id}$sqli$])")
    assert r_sqli.returncode == 0
    notices_exists = psql_exec("SELECT to_regclass('public.notices') IS NOT NULL;").stdout.strip()
    assert notices_exists == "t"

    report["abuse_tests"] = {
        "pass": True,
        "oversized_attendance_batch_201_blocked": True,
        "invalid_slot_state_subject_blocked": True,
        "oversized_notice_read_batch_501_blocked": True,
        "oversized_notice_id_300_blocked": True,
        "sql_injection_neutralized": True,
    }

    # 4. Performance overhead measurement of hardened RPCs (30 samples)
    att_lats, read_lats = [], []
    for i in range(30):
        t0 = time.perf_counter()
        as_role("authenticated", STUDENT_A, f"SELECT public.campusone_set_attendance_slot(1::smallint,262::smallint,{i % 8}::smallint,2::smallint,'')", check=True)
        att_lats.append((time.perf_counter() - t0) * 1000.0)
        t1 = time.perf_counter()
        as_role("authenticated", STUDENT_A, f"SELECT public.campusone_mark_notices_read(ARRAY['p7_perf_{i}'])", check=True)
        read_lats.append((time.perf_counter() - t1) * 1000.0)

    report["perf_overhead"] = {
        "attendance_slot_p50_ms": round(pct(att_lats, 50), 2),
        "attendance_slot_p95_ms": round(pct(att_lats, 95), 2),
        "mark_notice_read_p50_ms": round(pct(read_lats, 50), 2),
        "mark_notice_read_p95_ms": round(pct(read_lats, 95), 2),
        "note": "Includes psql subprocess spawn + BEGIN/SET ROLE/COMMIT overhead",
    }

    # Cleanup synthetic rows
    psql_exec(f"""
        DELETE FROM public.attendance_bitmaps WHERE user_id IN ('{STUDENT_A}', '{STUDENT_B}', '{SUSPENDED_U}');
        DELETE FROM public.notice_reads_buckets WHERE user_id IN ('{STUDENT_A}', '{STUDENT_B}', '{SUSPENDED_U}');
        DELETE FROM public.profiles WHERE id IN ('{STUDENT_A}', '{STUDENT_B}', '{SUSPENDED_U}');
        DELETE FROM auth.users WHERE id IN ('{STUDENT_A}', '{STUDENT_B}', '{SUSPENDED_U}');
    """)

    out_path = os.path.join(os.path.dirname(__file__), "phase7_security_results.json")
    with open(out_path, "w") as f:
        json.dump(report, f, indent=2)
    print(json.dumps(report, indent=2))


if __name__ == "__main__":
    run_suite()
