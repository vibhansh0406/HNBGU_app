import http from 'k6/http';
import { check, sleep } from 'k6';
import { Trend, Counter, Rate } from 'k6/metrics';

// ============================================================================
// CampusOne — Infrastructure-Aware End-to-End k6 Benchmark Suite (Phase 2)
// ============================================================================
// Compares 3 architecture configurations on identical datasets & 50 distinct
// synthetic student identities:
//   - CONFIG=A : Current CampusOne (CampusNoticeRealtimeSyncWorker forceRefresh=true)
//   - CONFIG=B : Optimized FCM Sync (notice-only incremental delta + jitter + dedupe)
//   - CONFIG=C : Optimized FCM Sync + Local KV Simulator (campusone-public-cache)
//
// Supported SCENARIO values:
//   returning_warm | new_cold | cache_hit | cache_miss_stampede |
//   burst | mixed | failure_kv_down | failure_expired_auth
//
// Safety: Hard-blocks production Supabase and deployed Workers unless
// pointed strictly at local isolated replica (127.0.0.1 / localhost).
// ============================================================================

const BASE_URL = (__ENV.BASE_URL || 'http://127.0.0.1:54321').replace(/\/+$/, '');
const ANON_KEY = __ENV.SUPABASE_ANON_KEY || 'local-anon-key';
const CONFIG = (__ENV.CONFIG || 'A').toUpperCase();
const SCENARIO = (__ENV.SCENARIO || 'burst').toLowerCase();
const BURST_DEVICES = parseInt(__ENV.BURST_DEVICES || '100', 10);
const BURST_VUS = parseInt(__ENV.BURST_VUS || '50', 10);

if (
  !BASE_URL.startsWith('http://127.0.0.1') &&
  !BASE_URL.startsWith('http://localhost')
) {
  throw new Error(
    `SAFETY ABORT: BASE_URL (${BASE_URL}) is not localhost. Never run aggressive load tests against live production or deployed Workers.`
  );
}

const sessionLatency = new Trend('campusone_session_ms', true);
const dbCallsPerSession = new Trend('campusone_db_calls_per_session', false);
const bytesPerSession = new Trend('campusone_bytes_per_session', false);
const errorRate = new Rate('campusone_errors');
const cacheHits = new Counter('campusone_kv_hits');
const cacheMisses = new Counter('campusone_kv_misses');

export const options = (() => {
  if (SCENARIO === 'burst') {
    return {
      scenarios: {
        burst_devices: {
          executor: 'shared-iterations',
          vus: Math.min(BURST_VUS, BURST_DEVICES),
          iterations: BURST_DEVICES,
          maxDuration: '3m',
        },
      },
      thresholds: {
        http_req_failed: ['rate<0.01'],
      },
    };
  }
  if (SCENARIO === 'cache_miss_stampede') {
    return {
      scenarios: {
        stampede: {
          executor: 'per-vu-iterations',
          vus: 50,
          iterations: 1,
          maxDuration: '30s',
        },
      },
    };
  }
  return {
    vus: parseInt(__ENV.VUS || '20', 10),
    duration: __ENV.DURATION || '20s',
  };
})();

export function setup() {
  // Fetch pool of 50 distinct synthetic student sessions (multi-course/sem/sec)
  const poolRes = http.get(`${BASE_URL}/test/student-pool?count=50`);
  if (poolRes.status !== 200) {
    throw new Error(`Failed to fetch student pool: HTTP ${poolRes.status}`);
  }
  const students = poolRes.json('students');

  // Pre-warm a realistic p_known SHA-256 map for returning students (all but 1 new notice)
  const s0 = students[0];
  const mRes = http.post(
    `${BASE_URL}/rest/v1/rpc/campusone_notice_manifest`,
    JSON.stringify({ p_section: s0.section_key, p_known: {} }),
    {
      headers: {
        apikey: ANON_KEY,
        Authorization: `Bearer ${s0.token}`,
        'Content-Type': 'application/json',
      },
    }
  );
  const rows = mRes.status === 200 ? mRes.json('rows') || [] : [];
  const knownMap = {};
  // Pretend student already has all notices except the 1 brand-new pushed notice
  for (let i = 1; i < rows.length; i++) {
    if (rows[i] && rows[i].k) knownMap[rows[i].k] = true;
  }

  return { students, knownMap };
}

function headersFor(student) {
  return {
    apikey: ANON_KEY,
    Authorization: `Bearer ${student.token}`,
    'Content-Type': 'application/json',
  };
}

function runWarmReturning(student, knownMap) {
  // 70% of warm opens happen within SyncPolicy.CHECK_INTERVAL_MILLIS (20m) -> 0 network calls
  if (Math.random() < 0.7) {
    dbCallsPerSession.add(0);
    bytesPerSession.add(0);
    sessionLatency.add(1); // local Room read ~1ms
    errorRate.add(false);
    return;
  }
  const h = headersFor(student);
  const t0 = Date.now();
  let bytes = 0;
  let calls = 0;
  const r1 = http.get(
    `${BASE_URL}/rest/v1/notice_reads?select=notice_id&user_id=eq.${student.uid}`,
    { headers: h }
  );
  calls++;
  bytes += (r1.body || '').length;

  const r2 = http.post(
    `${BASE_URL}/rest/v1/rpc/campusone_sync_fingerprint`,
    JSON.stringify({ p_section_key: student.section_key, p_college_id: student.college_id }),
    { headers: h }
  );
  calls++;
  bytes += (r2.body || '').length;

  sessionLatency.add(Date.now() - t0);
  dbCallsPerSession.add(calls);
  bytesPerSession.add(bytes);
  errorRate.add(!(r1.status === 200 && (r2.status === 200 || r2.status === 404)));
}

function runNewStudentCold(student) {
  const h = headersFor(student);
  const t0 = Date.now();
  let bytes = 0;
  let calls = 0;

  const rProf = http.get(`${BASE_URL}/rest/v1/profiles?select=*&id=eq.${student.uid}`, { headers: h });
  calls++; bytes += (rProf.body || '').length;

  const rMan = http.post(
    `${BASE_URL}/rest/v1/rpc/campusone_notice_manifest`,
    JSON.stringify({ p_section: student.section_key, p_known: {} }),
    { headers: h }
  );
  calls++; bytes += (rMan.body || '').length;

  const rTt1 = http.get(
    `${BASE_URL}/rest/v1/timetable_slots?select=*&course_code=eq.${student.course_id}&semester=eq.${student.semester}&section=eq.${student.section}`,
    { headers: h }
  );
  calls++; bytes += (rTt1.body || '').length;

  const rTt2 = http.get(`${BASE_URL}/rest/v1/timetable_slots?select=*&section_key=eq.global`, { headers: h });
  calls++; bytes += (rTt2.body || '').length;

  let rCal;
  if (CONFIG === 'C') {
    rCal = http.get(`${BASE_URL}/kv/v1/public-calendar?v=1`, { headers: h });
    if (rCal.headers['X-Cache'] === 'HIT') cacheHits.add(1); else { cacheMisses.add(1); calls++; }
  } else {
    rCal = http.get(`${BASE_URL}/rest/v1/academic_calendar_events?select=*&order=event_date.asc`, { headers: h });
    calls++;
  }
  bytes += (rCal.body || '').length;

  const rAtt = http.get(`${BASE_URL}/rest/v1/attendance_logs?select=*&user_id=eq.${student.uid}`, { headers: h });
  calls++; bytes += (rAtt.body || '').length;

  sessionLatency.add(Date.now() - t0);
  dbCallsPerSession.add(calls);
  bytesPerSession.add(bytes);
  errorRate.add(
    !(rProf.status === 200 && rMan.status === 200 && rTt1.status === 200 && rTt2.status === 200 && rCal.status === 200 && rAtt.status === 200)
  );
}

function runNotificationBurst(student, knownMap) {
  const h = headersFor(student);

  if (CONFIG === 'A') {
    // CURRENT CampusNoticeRealtimeSyncWorker: forceRefresh=true, 0 jitter
    const t0 = Date.now();
    let bytes = 0;
    let calls = 0;

    const rReads = http.get(`${BASE_URL}/rest/v1/notice_reads?select=notice_id&user_id=eq.${student.uid}`, { headers: h });
    calls++; bytes += (rReads.body || '').length;

    const rFp = http.post(
      `${BASE_URL}/rest/v1/rpc/campusone_sync_fingerprint`,
      JSON.stringify({ p_section_key: student.section_key, p_college_id: student.college_id }),
      { headers: h }
    );
    calls++; bytes += (rFp.body || '').length;

    const rTt1 = http.get(
      `${BASE_URL}/rest/v1/timetable_slots?select=*&course_code=eq.${student.course_id}&semester=eq.${student.semester}&section=eq.${student.section}`,
      { headers: h }
    );
    calls++; bytes += (rTt1.body || '').length;

    const rTt2 = http.get(`${BASE_URL}/rest/v1/timetable_slots?select=*&section_key=eq.global`, { headers: h });
    calls++; bytes += (rTt2.body || '').length;

    const rCal = http.get(`${BASE_URL}/rest/v1/academic_calendar_events?select=*&order=event_date.asc`, { headers: h });
    calls++; bytes += (rCal.body || '').length;

    const rMan = http.post(
      `${BASE_URL}/rest/v1/rpc/campusone_notice_manifest`,
      JSON.stringify({ p_section: student.section_key, p_known: knownMap }),
      { headers: h }
    );
    calls++; bytes += (rMan.body || '').length;

    const rAtt = http.get(`${BASE_URL}/rest/v1/attendance_logs?select=*&user_id=eq.${student.uid}`, { headers: h });
    calls++; bytes += (rAtt.body || '').length;

    sessionLatency.add(Date.now() - t0);
    dbCallsPerSession.add(calls);
    bytesPerSession.add(bytes);
    errorRate.add(!(rReads.status === 200 && rTt1.status === 200 && rCal.status === 200 && rMan.status === 200 && rAtt.status === 200));
    return;
  }

  if (CONFIG === 'B') {
    // OPTIMIZED FCM SYNC (P0): bounded jitter + notice-only incremental delta (no timetable/calendar/attendance!)
    sleep(Math.random() * 0.25); // scaled jitter representing 0-15s spread in production
    const t0 = Date.now();
    let bytes = 0;
    let calls = 0;

    const rMan = http.post(
      `${BASE_URL}/rest/v1/rpc/campusone_notice_manifest`,
      JSON.stringify({ p_section: student.section_key, p_known: knownMap }),
      { headers: h }
    );
    calls++; bytes += (rMan.body || '').length;

    const rReads = http.get(`${BASE_URL}/rest/v1/notice_reads?select=notice_id&user_id=eq.${student.uid}`, { headers: h });
    calls++; bytes += (rReads.body || '').length;

    sessionLatency.add(Date.now() - t0);
    dbCallsPerSession.add(calls);
    bytesPerSession.add(bytes);
    errorRate.add(!(rMan.status === 200 && rReads.status === 200));
    return;
  }

  // CONFIG === 'C': Optimized FCM Sync + Local Cloudflare KV Simulator for public HNBGU_AUTO notices
  sleep(Math.random() * 0.25);
  const t0 = Date.now();
  let bytes = 0;
  let calls = 0;

  const rKv = http.get(`${BASE_URL}/kv/v1/public-notices?v=1`, { headers: h });
  bytes += (rKv.body || '').length;
  if (rKv.headers['X-Cache'] === 'HIT') {
    cacheHits.add(1);
  } else {
    cacheMisses.add(1);
    calls++;
  }

  const rReads = http.get(`${BASE_URL}/rest/v1/notice_reads?select=notice_id&user_id=eq.${student.uid}`, { headers: h });
  calls++; bytes += (rReads.body || '').length;

  sessionLatency.add(Date.now() - t0);
  dbCallsPerSession.add(calls);
  bytesPerSession.add(bytes);
  errorRate.add(!(rKv.status === 200 && rReads.status === 200));
}

export default function (data) {
  const { students, knownMap } = data;
  const student = students[(__VU + __ITER) % students.length];

  if (SCENARIO === 'returning_warm') {
    runWarmReturning(student, knownMap);
    sleep(0.2);
  } else if (SCENARIO === 'new_cold') {
    runNewStudentCold(student);
    sleep(0.2);
  } else if (SCENARIO === 'cache_hit') {
    const t0 = Date.now();
    const r = http.get(`${BASE_URL}/kv/v1/public-notices?v=1`, { headers: headersFor(student) });
    sessionLatency.add(Date.now() - t0);
    bytesPerSession.add((r.body || '').length);
    if (r.headers['X-Cache'] === 'HIT') { cacheHits.add(1); dbCallsPerSession.add(0); }
    else { cacheMisses.add(1); dbCallsPerSession.add(1); }
    errorRate.add(r.status !== 200);
  } else if (SCENARIO === 'cache_miss_stampede') {
    const t0 = Date.now();
    const r = http.get(`${BASE_URL}/kv/v1/public-notices?v=stampede`, { headers: headersFor(student) });
    sessionLatency.add(Date.now() - t0);
    bytesPerSession.add((r.body || '').length);
    if (r.headers['X-Cache'] === 'HIT' || r.headers['X-Cache'] === 'COALESCED') cacheHits.add(1);
    else cacheMisses.add(1);
    errorRate.add(r.status !== 200);
  } else if (SCENARIO === 'burst') {
    runNotificationBurst(student, knownMap);
  } else if (SCENARIO === 'failure_kv_down') {
    const t0 = Date.now();
    const r = http.get(`${BASE_URL}/kv/v1/public-notices?v=1&simulate_kv_down=1`, { headers: headersFor(student) });
    sessionLatency.add(Date.now() - t0);
    dbCallsPerSession.add(1);
    errorRate.add(r.status !== 200);
  } else if (SCENARIO === 'failure_expired_auth') {
    const r = http.get(`${BASE_URL}/rest/v1/profiles?select=id`, {
      headers: { apikey: ANON_KEY, Authorization: 'Bearer expired.invalid.token' },
    });
    const rejectedCleanly = check(r, { 'expired JWT rejected (401)': (res) => res.status === 401 });
    errorRate.add(!rejectedCleanly);
  } else if (SCENARIO === 'mixed') {
    const roll = Math.random();
    if (roll < 0.55) runWarmReturning(student, knownMap);
    else if (roll < 0.85) runNotificationBurst(student, knownMap);
    else runNewStudentCold(student);
    sleep(0.2);
  }
}
