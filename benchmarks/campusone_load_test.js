import http from 'k6/http';
import { check, group, sleep } from 'k6';
import { Trend, Rate } from 'k6/metrics';

// ============================================================================
// CampusOne k6 Load Test (Local / Staging Supabase Only)
// ============================================================================
// Tests the 5 highest-traffic student journeys from CampusOne's Android client:
//   1. Sign in / session verify (GoTrue password grant; skips Google OAuth)
//   2. Home screen sync (profiles + academic_calendar_events)
//   3. Notice board sync (campusone_notice_manifest RPC + fallback + notice_reads)
//   4. Timetable & Attendance load (section + global timetable_slots + attendance_logs)
//   5. Community feed read + idempotent write (community_posts + notice_reads upsert)
//
// Explicitly SKIPPED (costly / external / side-effect services):
//   - /functions/v1/send-notification & send-test-notification (FCM push)
//   - /functions/v1/campusone-early-access (email invites)
//   - Google Sign-In OAuth & HNBGU AI router scripts
// ============================================================================

const SUPABASE_URL = (__ENV.SUPABASE_URL || 'http://127.0.0.1:54321').replace(/\/+$/, '');
const SUPABASE_ANON_KEY = __ENV.SUPABASE_ANON_KEY || '';
const TEST_EMAIL = __ENV.TEST_EMAIL || 'loadtest.student@campusone.local';
const TEST_PASSWORD = __ENV.TEST_PASSWORD || 'LoadTestPass123!';
const PREMINTED_JWT = __ENV.TEST_JWT || '';
const PREMINTED_UID = __ENV.TEST_UID || '';

// CampusOne student scope defaults (override via -e SECTION_KEY=... etc.)
const SECTION_KEY = __ENV.SECTION_KEY || 'btech_cse_sem4_a';
const COURSE_CODE = __ENV.COURSE_CODE || 'BTECH-CSE';
const SEMESTER = __ENV.SEMESTER || '4';
const SECTION = (__ENV.SECTION || 'A').toUpperCase();
const COLLEGE_ID = __ENV.COLLEGE_ID || 'hnbgu_birla';
const IS_SMOKE = __ENV.SMOKE === '1';

// Hard safety guard: never allow hitting CampusOne production
const BLOCKED_HOSTS = ['eorgwoncslexxzauziwi', 'campusone.in'];
for (const blocked of BLOCKED_HOSTS) {
  if (SUPABASE_URL.toLowerCase().includes(blocked)) {
    throw new Error(
      `SAFETY ABORT: SUPABASE_URL (${SUPABASE_URL}) matches production (${blocked}). ` +
      'Point this test ONLY at local Supabase (http://127.0.0.1:54321) or a dedicated staging project.'
    );
  }
}

const isLocalhost =
  SUPABASE_URL.startsWith('http://127.0.0.1') ||
  SUPABASE_URL.startsWith('http://localhost');

if (!isLocalhost && __ENV.ALLOW_STAGING !== '1') {
  throw new Error(
    `SAFETY ABORT: Non-local SUPABASE_URL (${SUPABASE_URL}) detected. ` +
    'Confirm it is a staging project by passing -e ALLOW_STAGING=1.'
  );
}

if (!SUPABASE_ANON_KEY) {
  throw new Error(
    'Missing SUPABASE_ANON_KEY. Pass it with: k6 run -e SUPABASE_ANON_KEY=... campusone_load_test.js'
  );
}

// Per-flow latency trends so you can see which screen slows down first
const homeSyncTrend = new Trend('campusone_home_sync_ms', true);
const noticesTrend = new Trend('campusone_notices_ms', true);
const timetableTrend = new Trend('campusone_timetable_attendance_ms', true);
const communityTrend = new Trend('campusone_community_feed_ms', true);
const writeNoticeReadTrend = new Trend('campusone_notice_read_write_ms', true);
const flowErrorRate = new Rate('campusone_flow_errors');

export const options = {
  stages: IS_SMOKE
    ? [
        { duration: '10s', target: 2 },
        { duration: '15s', target: 2 },
        { duration: '5s', target: 0 },
      ]
    : [
        // Stage 1: Warm-up to 20 concurrent students
        { duration: '1m', target: 20 },
        { duration: '2m', target: 20 },
        // Stage 2: Mid-day campus spike (50 concurrent students)
        { duration: '1m', target: 50 },
        { duration: '2m', target: 50 },
        // Stage 3: Morning class / exam notice rush (100 concurrent students)
        { duration: '1m', target: 100 },
        { duration: '3m', target: 100 },
        // Cool-down
        { duration: '1m', target: 0 },
      ],
  thresholds: {
    // Primary pass/fail criteria
    http_req_duration: ['p(95)<500'],
    http_req_failed: ['rate<0.01'],
    // Per-flow visibility thresholds
    campusone_home_sync_ms: ['p(95)<500'],
    campusone_notices_ms: ['p(95)<500'],
    campusone_timetable_attendance_ms: ['p(95)<500'],
    campusone_community_feed_ms: ['p(95)<500'],
    campusone_notice_read_write_ms: ['p(95)<500'],
    campusone_flow_errors: ['rate<0.01'],
  },
};

function authHeaders(token) {
  return {
    apikey: SUPABASE_ANON_KEY,
    Authorization: `Bearer ${token}`,
    'Content-Type': 'application/json',
  };
}

function thinkPause(minSec = 1, maxSec = 3) {
  sleep(minSec + Math.random() * (maxSec - minSec));
}

// Authenticate once in setup() so GoTrue's per-IP login rate limit doesn't
// artificially block 100 VUs before we measure database & PostgREST capacity.
export function setup() {
  if (PREMINTED_JWT && PREMINTED_UID) {
    return { token: PREMINTED_JWT, uid: PREMINTED_UID };
  }

  const loginRes = http.post(
    `${SUPABASE_URL}/auth/v1/token?grant_type=password`,
    JSON.stringify({ email: TEST_EMAIL, password: TEST_PASSWORD }),
    {
      headers: {
        apikey: SUPABASE_ANON_KEY,
        'Content-Type': 'application/json',
      },
      tags: { flow: 'auth_login' },
    }
  );

  const ok = check(loginRes, {
    'setup login succeeded (200)': (r) => r.status === 200,
    'setup login returned access_token': (r) => Boolean(r.json('access_token')),
  });

  if (!ok) {
    throw new Error(
      `Setup login failed (HTTP ${loginRes.status}): ${loginRes.body}. ` +
      'Create the test student user in local/staging Supabase Auth or pass TEST_JWT and TEST_UID.'
    );
  }

  return {
    token: loginRes.json('access_token'),
    uid: loginRes.json('user.id'),
  };
}

export default function (data) {
  const { token, uid } = data;
  const headers = authHeaders(token);
  let sampleNoticeId = null;

  // --------------------------------------------------------------------------
  // 1. Session Verify + Home Screen Sync (Profile + Academic Calendar)
  // --------------------------------------------------------------------------
  group('1_home_screen_sync', () => {
    const start = Date.now();

    const userRes = http.get(`${SUPABASE_URL}/auth/v1/user`, {
      headers,
      tags: { flow: 'auth_verify' },
    });

    const profileRes = http.get(
      `${SUPABASE_URL}/rest/v1/profiles?select=*&id=eq.${encodeURIComponent(uid)}`,
      { headers, tags: { flow: 'home_profile' } }
    );

    const calRes = http.get(
      `${SUPABASE_URL}/rest/v1/academic_calendar_events?select=*&order=event_date.asc`,
      { headers, tags: { flow: 'home_calendar' } }
    );

    homeSyncTrend.add(Date.now() - start);

    const passed = check(
      { userRes, profileRes, calRes },
      {
        'auth user 200': (r) => r.userRes.status === 200,
        'profile 200': (r) => r.profileRes.status === 200,
        'academic calendar 200': (r) => r.calRes.status === 200,
      }
    );
    flowErrorRate.add(!passed);
  });

  thinkPause(1, 2.5);

  // --------------------------------------------------------------------------
  // 2. Notice Board Sync (Manifest RPC + Fallback + Read State)
  // --------------------------------------------------------------------------
  group('2_notice_board_sync', () => {
    const start = Date.now();

    const manifestRes = http.post(
      `${SUPABASE_URL}/rest/v1/rpc/campusone_notice_manifest`,
      JSON.stringify({ p_section: SECTION_KEY, p_known: {} }),
      { headers, tags: { flow: 'notices_manifest_rpc' } }
    );

    let noticesOk = manifestRes.status === 200;

    if (noticesOk) {
      const rows = manifestRes.json('rows');
      if (Array.isArray(rows) && rows.length > 0 && rows[0].v) {
        try {
          const parsed = JSON.parse(rows[0].v);
          sampleNoticeId = parsed.id || null;
        } catch (_) {
          // ignore parse error if payload format differs
        }
      }
    } else {
      // Mirrors Android client fallback when manifest RPC is unavailable
      const fallbackRes = http.get(
        `${SUPABASE_URL}/rest/v1/notices?select=id,section_key,title,category,priority,is_pinned,created_at` +
          `&or=(section_key.eq.${encodeURIComponent(SECTION_KEY)},section_key.eq.global)` +
          '&order=created_at.desc&limit=50',
        { headers, tags: { flow: 'notices_fallback_rest' } }
      );
      noticesOk = fallbackRes.status === 200;
      if (noticesOk) {
        const list = fallbackRes.json();
        if (Array.isArray(list) && list.length > 0) {
          sampleNoticeId = list[0].id || null;
        }
      }
    }

    const readsRes = http.get(
      `${SUPABASE_URL}/rest/v1/notice_reads?select=notice_id&user_id=eq.${encodeURIComponent(uid)}`,
      { headers, tags: { flow: 'notices_read_state' } }
    );

    noticesTrend.add(Date.now() - start);

    const passed = check(readsRes, {
      'notices feed 200': () => noticesOk,
      'notice_reads 200': (r) => r.status === 200,
    });
    flowErrorRate.add(!passed);
  });

  thinkPause(1.5, 3);

  // --------------------------------------------------------------------------
  // 3. Timetable & Attendance Tabs
  // --------------------------------------------------------------------------
  group('3_timetable_and_attendance', () => {
    const start = Date.now();

    const scopedTtRes = http.get(
      `${SUPABASE_URL}/rest/v1/timetable_slots?select=*` +
        `&course_code=eq.${encodeURIComponent(COURSE_CODE)}` +
        `&semester=eq.${encodeURIComponent(SEMESTER)}` +
        `&section=eq.${encodeURIComponent(SECTION)}` +
        '&order=day_of_week.asc,start_time.asc',
      { headers, tags: { flow: 'timetable_scoped' } }
    );

    const globalTtRes = http.get(
      `${SUPABASE_URL}/rest/v1/timetable_slots?select=*&section_key=eq.global&order=day_of_week.asc,start_time.asc`,
      { headers, tags: { flow: 'timetable_global' } }
    );

    const attendanceRes = http.get(
      `${SUPABASE_URL}/rest/v1/attendance_logs?select=*&user_id=eq.${encodeURIComponent(uid)}`,
      { headers, tags: { flow: 'attendance_logs' } }
    );

    timetableTrend.add(Date.now() - start);

    const passed = check(
      { scopedTtRes, globalTtRes, attendanceRes },
      {
        'scoped timetable 200': (r) => r.scopedTtRes.status === 200,
        'global timetable 200': (r) => r.globalTtRes.status === 200,
        'attendance logs 200': (r) => r.attendanceRes.status === 200,
      }
    );
    flowErrorRate.add(!passed);
  });

  thinkPause(1, 2.5);

  // --------------------------------------------------------------------------
  // 4. Community Feed Read (Paginated)
  // --------------------------------------------------------------------------
  group('4_community_feed', () => {
    const start = Date.now();

    const feedRes = http.get(
      `${SUPABASE_URL}/rest/v1/community_posts?select=*` +
        `&college_id=eq.${encodeURIComponent(COLLEGE_ID)}` +
        '&order=created_at.desc&limit=20',
      { headers, tags: { flow: 'community_feed' } }
    );

    communityTrend.add(Date.now() - start);

    const passed = check(feedRes, {
      'community feed 200': (r) => r.status === 200,
    });
    flowErrorRate.add(!passed);
  });

  thinkPause(1, 2);

  // --------------------------------------------------------------------------
  // 5. Write Path: Mark a Notice Read (Idempotent Upsert)
  // --------------------------------------------------------------------------
  if (sampleNoticeId) {
    group('5_save_notice_read', () => {
      const start = Date.now();

      const writeRes = http.post(
        `${SUPABASE_URL}/rest/v1/notice_reads?on_conflict=notice_id,user_id`,
        JSON.stringify([{ notice_id: sampleNoticeId, user_id: uid }]),
        {
          headers: Object.assign({}, headers, {
            Prefer: 'resolution=merge-duplicates,return=minimal',
          }),
          tags: { flow: 'notice_read_write' },
        }
      );

      writeNoticeReadTrend.add(Date.now() - start);

      const passed = check(writeRes, {
        'notice_reads upsert 200/201/204': (r) =>
          r.status === 200 || r.status === 201 || r.status === 204,
      });
      flowErrorRate.add(!passed);
    });

    thinkPause(1, 2);
  }
}
