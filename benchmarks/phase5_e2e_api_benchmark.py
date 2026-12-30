#!/usr/bin/env python3
"""
CampusOne Phase 5 — Integrated End-to-End PostgREST API & Payload Benchmark
Compares Legacy Android HTTP sync paths vs Phase 5 integrated RPC + column-projected
+ gzip + bucketed read-state + binary attendance snapshot paths against local
PostgreSQL 15.20 + PostgREST 18.0.
"""
import base64
import gzip
import hashlib
import hmac
import json
import os
import signal
import statistics
import subprocess
import time
import urllib.error
import urllib.request

JWT_SECRET = "campusone-phase5-local-test-secret-32bytes!!"
PGRST_PORT = 3005
BASE = f"http://127.0.0.1:{PGRST_PORT}"

def make_jwt(sub: str, role: str = "authenticated") -> str:
    hdr = base64.urlsafe_b64encode(json.dumps({"alg": "HS256", "typ": "JWT"}).encode()).rstrip(b"=")
    pay = base64.urlsafe_b64encode(json.dumps({
        "sub": sub, "role": role, "exp": int(time.time()) + 3600
    }).encode()).rstrip(b"=")
    sig = base64.urlsafe_b64encode(
        hmac.new(JWT_SECRET.encode(), hdr + b"." + pay, hashlib.sha256).digest()
    ).rstrip(b"=")
    return f"{hdr.decode()}.{pay.decode()}.{sig.decode()}"

def http_req(method: str, path: str, token: str | None = None, body: dict | list | None = None, use_gzip: bool = False):
    headers = {"Accept": "application/json"}
    if token:
        headers["Authorization"] = f"Bearer {token}"
    if use_gzip:
        headers["Accept-Encoding"] = "gzip"
    data = None
    if body is not None:
        headers["Content-Type"] = "application/json"
        headers["Prefer"] = "return=representation"
        data = json.dumps(body).encode("utf-8")
    req = urllib.request.Request(f"{BASE}{path}", data=data, headers=headers, method=method)
    t0 = time.perf_counter()
    try:
        with urllib.request.urlopen(req, timeout=10) as resp:
            raw = resp.read()
            ms = (time.perf_counter() - t0) * 1000.0
            enc = resp.headers.get("Content-Encoding", "")
            decoded = gzip.decompress(raw) if "gzip" in enc.lower() else raw
            return resp.status, len(raw), len(decoded), ms, decoded.decode("utf-8", errors="replace")
    except urllib.error.HTTPError as e:
        raw = e.read()
        ms = (time.perf_counter() - t0) * 1000.0
        return e.code, len(raw), len(raw), ms, raw.decode("utf-8", errors="replace")

def get_two_student_ids():
    out = subprocess.check_output([
        "psql", "-h", "/tmp/pgsock", "-p", "54322", "-U", "postgres", "-d", "postgres",
        "-qAt", "-c", "SELECT id FROM public.profiles ORDER BY id LIMIT 2;"
    ], text=True).strip().splitlines()
    return out[0], out[1]

def main():
    s1, s2 = get_two_student_ids()
    tok1 = make_jwt(s1, "authenticated")
    tok2 = make_jwt(s2, "authenticated")
    tok_anon = make_jwt(s1, "anon")

    # Configure PostgREST 18
    conf = "/tmp/pgrst_phase5.conf"
    with open(conf, "w") as f:
        f.write(f"""
db-uri = "postgres://postgres@%2Ftmp%2Fpgsock:54322/postgres"
db-schemas = "public"
db-anon-role = "anon"
db-pool = 20
server-host = "127.0.0.1"
server-port = {PGRST_PORT}
jwt-secret = "{JWT_SECRET}"
""")
    # Ensure PostgREST auth.uid() reads request.jwt.claims->>'sub' too
    subprocess.check_call([
        "psql", "-h", "/tmp/pgsock", "-p", "54322", "-U", "postgres", "-d", "postgres", "-q", "-c",
        """
        CREATE OR REPLACE FUNCTION auth.uid() RETURNS uuid LANGUAGE sql STABLE AS $$
          SELECT coalesce(
            nullif(current_setting('request.jwt.claim.sub', true), ''),
            nullif((current_setting('request.jwt.claims', true)::jsonb ->> 'sub'), '')
          )::uuid;
        $$;
        """
    ])

    proc = subprocess.Popen(
        ["/tmp/bin/postgrest", conf],
        stdin=subprocess.DEVNULL, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL
    )
    try:
        # Wait for PostgREST ready
        for _ in range(40):
            try:
                urllib.request.urlopen(f"{BASE}/", timeout=1)
                break
            except Exception:
                time.sleep(0.15)

        def bench(name, fn, iters=20):
            times = []
            wire_bytes = 0
            raw_bytes = 0
            status = 0
            for _ in range(iters):
                status, wb, rb, ms, _ = fn()
                times.append(ms)
                wire_bytes = wb
                raw_bytes = rb
            times.sort()
            p50 = round(statistics.median(times), 2)
            p95 = round(times[int(len(times) * 0.95) - 1], 2)
            return {
                "status": status, "wire_bytes": wire_bytes, "raw_bytes": raw_bytes,
                "p50_ms": p50, "p95_ms": p95
            }

        results = {}
        # 1. Attendance restore: Legacy select(*) vs Phase 5 binary snapshot
        results["attendance_legacy_select_star"] = bench(
            "attendance_legacy",
            lambda: http_req("GET", f"/attendance_logs?select=*&user_id=eq.{s1}", tok1)
        )
        results["attendance_phase5_binary_snapshot"] = bench(
            "attendance_p5",
            lambda: http_req("POST", "/rpc/campusone_get_attendance_snapshot", tok1, {})
        )

        # 2. Notice read-state fetch: Legacy vs Phase 5 bucketed (full + incremental delta)
        results["reads_legacy_select"] = bench(
            "reads_legacy",
            lambda: http_req("GET", f"/notice_reads?select=notice_id&user_id=eq.{s1}", tok1)
        )
        results["reads_phase5_buckets_full"] = bench(
            "reads_p5_full",
            lambda: http_req("POST", "/rpc/campusone_get_read_notices", tok1, {"p_since_ms": 0})
        )
        future_ms = int(time.time() * 1000) + 60_000
        results["reads_phase5_buckets_delta_noop"] = bench(
            "reads_p5_delta",
            lambda: http_req("POST", "/rpc/campusone_get_read_notices", tok1, {"p_since_ms": future_ms})
        )

        # 3. Profile fetch: Legacy select(*) vs Phase 5 explicit projection
        results["profile_legacy_select_star"] = bench(
            "profile_legacy",
            lambda: http_req("GET", f"/profiles?select=*&id=eq.{s1}", tok1)
        )
        results["profile_phase5_projected"] = bench(
            "profile_p5",
            lambda: http_req("GET", f"/profiles?select=id,full_name,email,role,college_id,college_name,course_id,course_name,semester,section,is_suspended&id=eq.{s1}", tok1)
        )

        # 4. Attendance batch write (5 marks in 1 roundtrip)
        batch_payload = {"p_entries": [
            {"subject_id": "CS501_HEAVY", "sem_key": 262, "date_iso": "2026-06-17", "slot_id": f"s{i}", "state": 2, "note": ""}
            for i in range(5)
        ]}
        results["attendance_phase5_batch_5_write"] = bench(
            "att_batch_write",
            lambda: http_req("POST", "/rpc/campusone_set_attendance_batch", tok1, batch_payload),
            iters=10
        )

        # 5. Cross-device consistency & security tests via live HTTP
        # Device 1 marks a notice read
        st_mark, _, _, _, _ = http_req("POST", "/rpc/campusone_mark_notices_read", tok1, {"p_notice_ids": ["notice-xdevice-999"]})
        # Device 2 (same user) fetches read state
        st_d2, _, _, _, body_d2 = http_req("POST", "/rpc/campusone_get_read_notices", tok1, {"p_since_ms": 0})
        d2_has_notice = "notice-xdevice-999" in body_d2
        # Student 2 fetches read state -> must NOT see notice-xdevice-999
        st_s2, _, _, _, body_s2 = http_req("POST", "/rpc/campusone_get_read_notices", tok2, {"p_since_ms": 0})
        s2_leaked = "notice-xdevice-999" in body_s2
        # Anon calls RPC -> must be rejected (401/403)
        st_anon_reads, _, _, _, _ = http_req("POST", "/rpc/campusone_get_read_notices", tok_anon, {"p_since_ms": 0})
        st_anon_att, _, _, _, _ = http_req("POST", "/rpc/campusone_get_attendance_snapshot", tok_anon, {})

        security = {
            "device1_mark_http": st_mark,
            "device2_fetch_http": st_d2,
            "device2_sees_read_notice": d2_has_notice,
            "student2_fetch_http": st_s2,
            "student2_cross_account_leak": s2_leaked,
            "anon_reads_rpc_http": st_anon_reads,
            "anon_attendance_rpc_http": st_anon_att,
        }

        out = {"benchmarks": results, "security_and_cross_device": security}
        with open("benchmarks/phase5_e2e_api_results.json", "w") as f:
            json.dump(out, f, indent=2)

        print("=== Phase 5 Integrated PostgREST HTTP Benchmarks ===")
        for k, v in results.items():
            print(f"  {k:36s} | HTTP {v['status']} | {v['raw_bytes']:7d} B | p50={v['p50_ms']:5.2f}ms | p95={v['p95_ms']:5.2f}ms")
        print("=== Cross-Device & Security Verification ===")
        print(json.dumps(security, indent=2))
    finally:
        proc.send_signal(signal.SIGTERM)
        proc.wait(timeout=5)

if __name__ == "__main__":
    main()
