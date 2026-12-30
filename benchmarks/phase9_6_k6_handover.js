/**
 * CampusOne Phase 9.6 — Independent k6 Staging Load-Test Handover
 *
 * Scenarios (select via SCENARIO env var; defaults to 'steady_4k_dau'):
 *   - steady_4k_dau : 4,000 DAU with 2.5x evening peak (5 sessions/DAU/day ≈ 0.23 sessions/s avg,
 *                     ~0.58 sessions/s peak; modeled at 1–4 RPS steady load for 15 min)
 *   - exam_week     : 4x burst after an urgent exam datesheet / notice publication (10 min ramp+hold)
 *   - soak_120m     : 120-minute sustained soak to detect memory/WAL/connection/latency drift
 *
 * Required environment variables (NEVER hardcode secrets):
 *   STAGING_SUPABASE_URL       Staging Supabase HTTPS URL
 *   STAGING_SUPABASE_ANON_KEY  Staging anon key (public read key; NEVER service_role)
 *   TEST_USER_JWT      Short-lived staging student JWT for RLS-protected endpoints
 *   STAGING_PUBLIC_CACHE_URL   (optional) staging Worker HTTPS URL
 *   STAGING_PROJECT_REF       Explicit staging project reference
 *   TEST_SECTION_KEY   (optional) defaults to 'hnbgu_bsc_cs_sem3_secA'
 *   TEST_COLLEGE_ID    (optional) defaults to 'hnbgu'
 *
 * Example:
 *   SCENARIO=steady_4k_dau k6 run benchmarks/phase9_6_k6_handover.js
 *   SCENARIO=exam_week     k6 run benchmarks/phase9_6_k6_handover.js
 *   SCENARIO=soak_120m     k6 run benchmarks/phase9_6_k6_handover.js
 *
 * IMPORTANT: Run against STAGING only. Never run load tests against production.
 * This workload uses one student JWT: it is an endpoint load profile, not
 * proof of 4,000 distinct users or real authentication/attendance behaviour.
 */

import http from 'k6/http';
import { check, sleep, group } from 'k6';
import { Rate, Trend } from 'k6/metrics';
import encoding from 'k6/encoding';

const SUPABASE_URL = (__ENV.STAGING_SUPABASE_URL || '').replace(/\/+$/, '');
const SUPABASE_ANON_KEY = __ENV.STAGING_SUPABASE_ANON_KEY || '';
const TEST_USER_JWT = __ENV.TEST_USER_JWT || '';
const PUBLIC_CACHE_URL = (__ENV.STAGING_PUBLIC_CACHE_URL || '').replace(/\/+$/, '');
const SECTION_KEY = __ENV.TEST_SECTION_KEY || 'hnbgu_bsc_cs_sem3_secA';
const COLLEGE_ID = __ENV.TEST_COLLEGE_ID || 'hnbgu';
const SCENARIO = __ENV.SCENARIO || 'steady_4k_dau';

const STAGING_REF = __ENV.STAGING_PROJECT_REF || '';
const PRODUCTION_REF = 'eorgwoncslexxzauziwi';
if (!/^[a-z0-9]{20}$/.test(STAGING_REF) || STAGING_REF === PRODUCTION_REF ||
    SUPABASE_URL !== `https://${STAGING_REF}.supabase.co` ||
    !SUPABASE_ANON_KEY || !TEST_USER_JWT) {
  throw new Error('Explicit isolated staging project ref, matching URL, anon key and student JWT required; production is prohibited.');
}
if (PUBLIC_CACHE_URL && !/^https:\/\/campusone-public-cache-staging\.[a-z0-9-]+\.workers\.dev$/.test(PUBLIC_CACHE_URL)) {
  throw new Error('Only a separately named campusone-public-cache-staging Worker is permitted.');
}


// Reject privileged keys before any HTTP traffic. These local checks do not
// authenticate a JWT; the staging origin must still verify its signature.
function jwtClaims(token) {
  try { return JSON.parse(encoding.b64decode(token.split('.')[1], 'rawurl', 's')); }
  catch { throw new Error('Expected a valid staging JWT'); }
}
const userClaims = jwtClaims(TEST_USER_JWT);
if (userClaims.role !== 'authenticated' || userClaims.iss !== SUPABASE_URL + '/auth/v1') {
  throw new Error('TEST_USER_JWT must be an authenticated staging user token');
}
if (!SUPABASE_ANON_KEY.startsWith('sb_publishable_')) {
  const anonClaims = jwtClaims(SUPABASE_ANON_KEY);
  if (anonClaims.role !== 'anon' || (anonClaims.ref && anonClaims.ref !== STAGING_REF)) {
    throw new Error('Only a staging anon/publishable key is permitted');
  }
}
const minimumSeconds = {steady_4k_dau: 900, exam_week: 600, soak_120m: 7200}[SCENARIO];
if (!minimumSeconds || !Number.isFinite(userClaims.exp) || userClaims.exp <= Date.now()/1000 + minimumSeconds + 60) {
  throw new Error('Staging JWT must remain valid for the selected scenario plus 60 seconds; do not extend production JWT lifetime.');
}

const fpDuration = new Trend('c1_sync_fingerprint_ms', true);
const manifestV2Duration = new Trend('c1_manifest_v2_ms', true);
const noticesRlsDuration = new Trend('c1_notices_rls_ms', true);
const edgeCacheDuration = new Trend('c1_edge_cache_ms', true);
const edgeErrRate = new Rate('c1_edge_cache_error_rate');
// Body estimate only, not TLS / headers / billing bytes. Use k6 data_received for actual aggregate transfer.
const responseWireBytes = new Trend('c1_response_body_estimate_bytes');

const scenarios = {
  steady_4k_dau: {
    executor: 'constant-arrival-rate',
    rate: 2,
    timeUnit: '1s',
    duration: '15m',
    preAllocatedVUs: 20,
    maxVUs: 80,
  },
  exam_week: {
    executor: 'ramping-arrival-rate',
    startRate: 2,
    timeUnit: '1s',
    preAllocatedVUs: 40,
    maxVUs: 200,
    stages: [
      { target: 8, duration: '2m' },
      { target: 16, duration: '3m' },
      { target: 24, duration: '2m' },
      { target: 4, duration: '3m' },
    ],
  },
  soak_120m: {
    executor: 'constant-arrival-rate',
    rate: 2,
    timeUnit: '1s',
    duration: '120m',
    preAllocatedVUs: 20,
    maxVUs: 80,
  },
};

if (!scenarios[SCENARIO]) {
  throw new Error(`Unknown SCENARIO=${SCENARIO}. Expected one of: ${Object.keys(scenarios).join(', ')}`);
}

export const options = {
  scenarios: { [SCENARIO]: scenarios[SCENARIO] },
  thresholds: {
    http_req_failed: ['rate<0.001'],
    checks: ['rate>0.99'],
    dropped_iterations: ['count==0'],
    c1_sync_fingerprint_ms: ['p(95)<300'],
    c1_manifest_v2_ms: ['p(95)<500'],
    c1_notices_rls_ms: ['p(95)<600'],
    ...(PUBLIC_CACHE_URL ? { c1_edge_cache_ms: ['p(95)<250'], c1_edge_cache_error_rate: ['rate<0.01'] } : {}),
  },
  discardResponseBodies: false,
  maxRedirects: 0,
};

function authHeaders() {
  return {
    apikey: SUPABASE_ANON_KEY,
    Authorization: `Bearer ${TEST_USER_JWT}`,
    'Content-Type': 'application/json',
    'Accept-Encoding': 'gzip',
  };
}

let cachedManifestHash = null;
let cachedNoticeEtag = null;

function recordBytes(res) {
  const raw = res.headers['Content-Length'];
  const bytes = raw ? parseInt(raw, 10) : (res.body ? res.body.length : 0);
  if (Number.isFinite(bytes)) responseWireBytes.add(bytes);
}

export default function () {
  const roll = Math.random();

  group('sync_fingerprint', () => {
    const res = http.post(
      `${SUPABASE_URL}/rest/v1/rpc/campusone_sync_fingerprint`,
      JSON.stringify({ p_section_key: SECTION_KEY, p_college_id: COLLEGE_ID }),
      { headers: authHeaders(), tags: { endpoint: 'sync_fingerprint' } }
    );
    fpDuration.add(res.timings.duration);
    recordBytes(res);
    check(res, {
      'fingerprint 200': (r) => r.status === 200,
      'fingerprint has notices & academic_calendar': (r) => {
        try {
          const j = r.json();
          return Boolean(j && j.notices && j.academic_calendar);
        } catch {
          return false;
        }
      },
    });
  });

  // 70% unchanged manifest v2 check, 20% full/delta manifest v2, 10% direct RLS notices GET
  if (roll < 0.70 && cachedManifestHash) {
    group('manifest_v2_unchanged', () => {
      const res = http.post(
        `${SUPABASE_URL}/rest/v1/rpc/campusone_notice_manifest_v2`,
        JSON.stringify({
          p_section: SECTION_KEY,
          p_known: {},
          p_manifest_hash: cachedManifestHash,
        }),
        { headers: authHeaders(), tags: { endpoint: 'manifest_v2_unchanged' } }
      );
      manifestV2Duration.add(res.timings.duration);
      recordBytes(res);
      check(res, {
        'manifest v2 unchanged 200': (r) => r.status === 200,
        'manifest v2 compact or valid changed response': (r) => {
          try {
            const body = r.json();
            if (!body || typeof body.m !== 'string' || body.m.length !== 64) return false;
            if (body.unchanged === true) return Boolean(r.body && r.body.length < 256);
            if (body.unchanged === false && Array.isArray(body.rows)) {
              cachedManifestHash = body.m;
              return true;
            }
            return false;
          } catch { return false; }
        },
      });
    });
  } else if (roll < 0.90) {
    group('manifest_v2_fetch', () => {
      const res = http.post(
        `${SUPABASE_URL}/rest/v1/rpc/campusone_notice_manifest_v2`,
        JSON.stringify({ p_section: SECTION_KEY, p_known: {}, p_manifest_hash: null }),
        { headers: authHeaders(), tags: { endpoint: 'manifest_v2_fetch' } }
      );
      manifestV2Duration.add(res.timings.duration);
      recordBytes(res);
      const ok = check(res, { 'manifest v2 fetch 200': (r) => r.status === 200 });
      if (ok) {
        try {
          const j = res.json();
          if (j && typeof j.m === 'string' && j.m.length === 64) {
            cachedManifestHash = j.m;
          }
        } catch {
          // ignore parse errors; threshold catches failures
        }
      }
    });
  } else {
    group('notices_rls_direct', () => {
      const res = http.get(
        `${SUPABASE_URL}/rest/v1/notices?select=id,section_key,title,created_at,is_official,is_hidden,source_origin&or=(section_key.eq.${encodeURIComponent(SECTION_KEY)},section_key.eq.global)&order=created_at.desc&limit=300`,
        { headers: authHeaders(), tags: { endpoint: 'notices_rls_direct' } }
      );
      noticesRlsDuration.add(res.timings.duration);
      recordBytes(res);
      check(res, { 'notices direct GET 200': (r) => r.status === 200 });
    });
  }

  // Optional Cloudflare Worker public edge cache check (strictly public, no auth headers)
  if (PUBLIC_CACHE_URL) {
    group('public_edge_cache', () => {
      const headers = { Accept: 'application/json', 'Accept-Encoding': 'gzip' };
      if (cachedNoticeEtag) headers['If-None-Match'] = cachedNoticeEtag;
      const res = http.get(`${PUBLIC_CACHE_URL}/v1/public/notices`, {
        headers,
        tags: { endpoint: 'public_edge_notices' },
      });
      edgeCacheDuration.add(res.timings.duration);
      const ok = res.status === 200 || res.status === 304;
      edgeErrRate.add(!ok);
      if (res.status === 200 && res.headers['Etag']) {
        cachedNoticeEtag = res.headers['Etag'];
      }
      check(res, { 'edge cache 200 or 304': () => ok });
    });
  }

  sleep(0.2);
}
