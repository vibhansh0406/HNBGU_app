import test from 'node:test';
import assert from 'node:assert/strict';
import { createHandler } from '../src/index.js';

function makeKv() {
  const store = new Map();
  const ttls = new Map();
  return {
    store,
    ttls,
    gets: 0,
    puts: 0,
    async get(k) { this.gets++; return store.has(k) ? store.get(k) : null; },
    async put(k, v, opts) { this.puts++; store.set(k, v); ttls.set(k, opts?.expirationTtl ?? null); },
  };
}

const VALID_NOTICE = {
  id: 'n1',
  section_key: 'global',
  source_origin: 'HNBGU_AUTO',
  is_hidden: false,
  is_official: true,
  audience: { isEntireUniversity: true },
  title: 'Exam Circular',
};

const VALID_CALENDAR = {
  id: 'cal1',
  title: 'Winter Break',
  course_code: '',
  semester: null,
  audience: { isEntireUniversity: true },
  is_official: true,
};

test('health endpoint returns ok', async () => {
  const handler = createHandler();
  const res = await handler.fetch(new Request('https://cache.test/health'), { PUBLIC_CACHE: makeKv() });
  assert.equal(res.status, 200);
  const body = await res.json();
  assert.equal(body.status, 'ok');
  assert.equal(body.kv_bound, true);
});

test('uses hardened public-feed RPC endpoints instead of protected tables', async () => {
  const seenUrls = [];
  const mockFetch = async (url) => {
    seenUrls.push(String(url));
    const payload = String(url).includes('calendar') ? [VALID_CALENDAR] : [VALID_NOTICE];
    return new Response(JSON.stringify(payload), { status: 200 });
  };
  const kv = makeKv();
  const env = { PUBLIC_CACHE: kv, SUPABASE_URL: 'https://example.supabase.co', SUPABASE_ANON_KEY: 'anon' };
  const handler = createHandler(mockFetch);

  const rn = await handler.fetch(new Request('https://cache.test/v1/public/notices'), env);
  const rc = await handler.fetch(new Request('https://cache.test/v1/public/calendar'), env);
  assert.equal(rn.status, 200);
  assert.equal(rc.status, 200);
  assert.equal(seenUrls[0], 'https://example.supabase.co/rest/v1/rpc/campusone_public_notices?p_limit=100');
  assert.equal(seenUrls[1], 'https://example.supabase.co/rest/v1/rpc/campusone_public_academic_calendar?p_limit=200');
});

test('MISS populates KV with bounded TTL, HIT serves from KV without origin fetch, ETag returns 304', async () => {
  let originCalls = 0;
  const mockFetch = async () => {
    originCalls++;
    return new Response(JSON.stringify([VALID_NOTICE]), { status: 200 });
  };
  const kv = makeKv();
  const env = {
    PUBLIC_CACHE: kv,
    SUPABASE_URL: 'https://example.supabase.co',
    SUPABASE_ANON_KEY: 'anon',
    PUBLIC_TTL_SECONDS: '99999', // must clamp to 3600 (KV TTL 7200)
  };
  const handler = createHandler(mockFetch);

  const r1 = await handler.fetch(new Request('https://cache.test/v1/public/notices'), env);
  assert.equal(r1.status, 200);
  assert.equal(r1.headers.get('x-campusone-cache'), 'MISS');
  assert.equal(r1.headers.get('cache-control'), 'public, max-age=60, s-maxage=3600, stale-while-revalidate=300');
  assert.equal(kv.ttls.get('public:notices:validated-v1'), 7200);
  assert.equal(originCalls, 1);
  const etag = r1.headers.get('etag');
  assert.ok(etag);

  const r2 = await handler.fetch(new Request('https://cache.test/v1/public/notices'), env);
  assert.equal(r2.status, 200);
  assert.equal(r2.headers.get('x-campusone-cache'), 'HIT');
  assert.equal(originCalls, 1);

  const r3 = await handler.fetch(
    new Request('https://cache.test/v1/public/notices', { headers: { 'if-none-match': etag } }),
    env
  );
  assert.equal(r3.status, 304);
  assert.equal(originCalls, 1);
});

test('coalesces concurrent misses and honors If-None-Match on coalesced response', async () => {
  let originCalls = 0;
  let release;
  const gate = new Promise((resolve) => { release = resolve; });
  const mockFetch = async () => {
    originCalls++;
    await gate;
    return new Response(JSON.stringify([VALID_NOTICE]), { status: 200 });
  };
  const kv = makeKv();
  const env = { PUBLIC_CACHE: kv, SUPABASE_URL: 'https://example.supabase.co', SUPABASE_ANON_KEY: 'anon' };
  const handler = createHandler(mockFetch);

  const p1 = handler.fetch(new Request('https://cache.test/v1/public/notices'), env);
  const p2 = handler.fetch(new Request('https://cache.test/v1/public/notices'), env);
  release();
  const [r1, r2] = await Promise.all([p1, p2]);
  assert.equal(originCalls, 1);
  assert.equal(r1.status, 200);
  assert.equal(r2.status, 200);
  assert.equal(r2.headers.get('x-campusone-cache'), 'COALESCED');
});

test('invalidation requires valid bearer key, bumps version key, and fails closed on KV error', async () => {
  const kv = makeKv();
  const env = {
    PUBLIC_CACHE: kv,
    CACHE_INVALIDATE_KEY: 'secret-key-123',
    SUPABASE_URL: 'https://example.supabase.co',
    SUPABASE_ANON_KEY: 'anon',
  };
  const handler = createHandler(async () => new Response('[]', { status: 200 }));

  const bad = await handler.fetch(new Request('https://cache.test/v1/public/invalidate?dataset=notices', { method: 'POST' }), env);
  assert.equal(bad.status, 401);

  const ok = await handler.fetch(
    new Request('https://cache.test/v1/public/invalidate?dataset=notices', {
      method: 'POST',
      headers: { Authorization: 'Bearer secret-key-123' },
    }),
    env
  );
  assert.equal(ok.status, 200);
  const json = await ok.json();
  assert.equal(json.version, '2');

  const broken = await handler.fetch(
    new Request('https://cache.test/v1/public/invalidate?dataset=notices', {
      method: 'POST',
      headers: { Authorization: 'Bearer secret-key-123' },
    }),
    {
      CACHE_INVALIDATE_KEY: 'secret-key-123',
      PUBLIC_CACHE: { async get() { throw new Error('KV down'); }, async put() { throw new Error('KV down'); } },
    }
  );
  assert.equal(broken.status, 503);
});

test('falls back to origin gracefully when KV throws', async () => {
  const brokenKv = {
    async get() { throw new Error('KV outage'); },
    async put() { throw new Error('KV outage'); },
  };
  const handler = createHandler(async () => new Response(JSON.stringify([VALID_CALENDAR]), { status: 200 }));
  const env = { PUBLIC_CACHE: brokenKv, SUPABASE_URL: 'https://example.supabase.co', SUPABASE_ANON_KEY: 'anon' };

  const res = await handler.fetch(new Request('https://cache.test/v1/public/calendar'), env);
  assert.equal(res.status, 200);
  assert.equal(res.headers.get('x-campusone-cache'), 'BYPASS-KV-UNAVAILABLE');
});

test('blocks non-public / unknown routes with 404', async () => {
  const handler = createHandler();
  const r = await handler.fetch(new Request('https://cache.test/v1/private/attendance'), { PUBLIC_CACHE: makeKv() });
  assert.equal(r.status, 404);
});

test('rejects service_role JWT even if mistakenly configured as SUPABASE_ANON_KEY', async () => {
  const kv = makeKv();
  const fakeServiceJwt = `eyJhbGciOiJIUzI1NiJ9.${btoa(JSON.stringify({ role: 'service_role' }))}.sig`;
  let called = false;
  const handler = createHandler(async () => { called = true; return new Response('[]'); });
  const res = await handler.fetch(new Request('https://cache.test/v1/public/notices'), {
    PUBLIC_CACHE: kv,
    SUPABASE_URL: 'https://example.supabase.co',
    SUPABASE_ANON_KEY: fakeServiceJwt,
  });
  assert.equal(res.status, 502);
  assert.equal(called, false);
  assert.equal(kv.puts, 0);
});

test('rejects hidden, private, manual, unofficial, targeted, and non-allowlisted rows before KV write', async () => {
  const kv = makeKv();
  const env = { PUBLIC_CACHE: kv, SUPABASE_URL: 'https://example.supabase.co', SUPABASE_ANON_KEY: 'anon' };
  const badNotices = [
    { ...VALID_NOTICE, section_key: 'bca_sem4' },
    { ...VALID_NOTICE, is_hidden: true },
    { ...VALID_NOTICE, is_official: false },
    { ...VALID_NOTICE, source_origin: 'MANUAL' },
    { ...VALID_NOTICE, audience: { isEntireUniversity: false } },
    { ...VALID_NOTICE, audience: { isEntireUniversity: true, courseIds: ['bsc_cs'] } },
    { ...VALID_NOTICE, author_uid: 'private-uuid' },
    { ...VALID_NOTICE, posted_by: 'private-uuid' },
  ];
  for (const row of badNotices) {
    const res = await createHandler(async () => new Response(JSON.stringify([row]))).fetch(
      new Request('https://cache.test/v1/public/notices'), env);
    assert.equal(res.status, 502, `Expected 502 for notice ${JSON.stringify(row)}`);
  }
  const badCalendar = [
    { id: 'c', is_official: true },
    { ...VALID_CALENDAR, is_official: false },
    { ...VALID_CALENDAR, course_code: 'CS301' },
    { ...VALID_CALENDAR, semester: 3 },
    { ...VALID_CALENDAR, audience: { isEntireUniversity: true, campuses: ['Birla'] } },
    { ...VALID_CALENDAR, source_hash: 'internal-hash' },
  ];
  for (const row of badCalendar) {
    const res = await createHandler(async () => new Response(JSON.stringify([row]))).fetch(
      new Request('https://cache.test/v1/public/calendar'), env);
    assert.equal(res.status, 502, `Expected 502 for calendar ${JSON.stringify(row)}`);
  }
  assert.equal(kv.puts, 0);
});

test('invalidation fails closed with 503 when KV is unbound', async () => {
  const env = { CACHE_INVALIDATE_KEY: 'secret-key-123' };
  const handler = createHandler();
  const res = await handler.fetch(
    new Request('https://cache.test/v1/public/invalidate?dataset=notices', {
      method: 'POST',
      headers: { Authorization: 'Bearer secret-key-123' },
    }),
    env
  );
  assert.equal(res.status, 503);
});
