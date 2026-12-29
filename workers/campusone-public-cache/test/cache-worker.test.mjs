import test from 'node:test';
import assert from 'node:assert/strict';
import { createHandler } from '../src/index.js';

function makeKv() {
  const store = new Map();
  return {
    store,
    gets: 0,
    puts: 0,
    async get(k) { this.gets++; return store.has(k) ? store.get(k) : null; },
    async put(k, v) { this.puts++; store.set(k, v); },
  };
}

test('health endpoint returns ok', async () => {
  const handler = createHandler();
  const res = await handler.fetch(new Request('https://cache.test/health'), { PUBLIC_CACHE: makeKv() });
  assert.equal(res.status, 200);
  const body = await res.json();
  assert.equal(body.status, 'ok');
  assert.equal(body.kv_bound, true);
});

test('MISS populates KV, HIT serves from KV without origin fetch, ETag returns 304', async () => {
  let originCalls = 0;
  const mockFetch = async () => {
    originCalls++;
    return new Response(JSON.stringify([{ id: 'n1', section_key: 'global', source_origin: 'HNBGU_AUTO', is_hidden: false, audience: { isEntireUniversity: true }, title: 'Exam Circular' }]), { status: 200 });
  };
  const kv = makeKv();
  const env = { PUBLIC_CACHE: kv, SUPABASE_URL: 'https://example.supabase.co', SUPABASE_ANON_KEY: 'anon' };
  const handler = createHandler(mockFetch);

  const r1 = await handler.fetch(new Request('https://cache.test/v1/public/notices'), env);
  assert.equal(r1.status, 200);
  assert.equal(r1.headers.get('x-campusone-cache'), 'MISS');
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

test('invalidation requires valid bearer key and bumps version key', async () => {
  const kv = makeKv();
  const env = { PUBLIC_CACHE: kv, CACHE_INVALIDATE_KEY: 'secret-key-123', SUPABASE_URL: 'https://example.supabase.co', SUPABASE_ANON_KEY: 'anon' };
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
});

test('falls back to origin gracefully when KV throws', async () => {
  const brokenKv = {
    async get() { throw new Error('KV outage'); },
    async put() { throw new Error('KV outage'); },
  };
  const handler = createHandler(async () => new Response('[{"id":"cal1","audience":{"isEntireUniversity":true},"is_official":true}]', { status: 200 }));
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

test('rejects restricted or hidden notices before writing to public KV', async () => {
  const kv = makeKv();
  const mockFetch = async () =>
    new Response(
      JSON.stringify([{ id: 'priv1', section_key: 'bca_sem4', source_origin: 'HNBGU_AUTO', is_hidden: false }]),
      { status: 200 }
    );
  const env = { PUBLIC_CACHE: kv, SUPABASE_URL: 'https://example.supabase.co', SUPABASE_ANON_KEY: 'anon' };
  const handler = createHandler(mockFetch);
  const res = await handler.fetch(new Request('https://cache.test/v1/public/notices'), env);
  assert.equal(res.status, 502);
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

test('global scope alone does not authorize public caching', async () => {
  const kv = makeKv();
  const env = { PUBLIC_CACHE: kv, SUPABASE_URL: 'https://example.supabase.co', SUPABASE_ANON_KEY: 'anon' };
  for (const row of [
    { id: 'n', section_key: 'global', source_origin: 'HNBGU_AUTO', is_hidden: false, audience: { isEntireUniversity: false } },
    { id: 'n', section_key: 'global', source_origin: 'HNBGU_AUTO', is_hidden: false },
  ]) {
    const res = await createHandler(async () => new Response(JSON.stringify([row]))).fetch(
      new Request('https://cache.test/v1/public/notices'), env);
    assert.equal(res.status, 502);
  }
  const calendar = await createHandler(async () => new Response('[{"id":"c","is_official":true}]')).fetch(
    new Request('https://cache.test/v1/public/calendar'), env);
  assert.equal(calendar.status, 502);
  assert.equal(kv.puts, 0);
});
