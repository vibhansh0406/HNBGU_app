// GET /status/api/status — proxies the live monitoring Worker, edge-cached
// (Cache API L1 + Upstash Redis L2, 30s TTL).
import { redis } from '../../_lib/redis.js';

const UPSTREAM = 'https://campusone-status.vvibhansh.workers.dev/api/status';
const TTL = 30;
const CACHE_KEY = 'cache:status';
const HEADERS = {
  'content-type': 'application/json',
  'cache-control': 'public, max-age=15, s-maxage=30, stale-while-revalidate=60',
};

export async function onRequestGet(context) {
  const { request, env, waitUntil } = context;
  const cache = typeof caches !== 'undefined' && caches.default ? caches.default : null;

  if (cache) {
    try {
      const hit = await cache.match(request);
      if (hit) return hit;
    } catch {
      /* cache miss */
    }
  }

  const cached = await redis(env, 'GET', CACHE_KEY);
  if (cached) {
    const res = new Response(cached, { headers: HEADERS });
    if (cache && waitUntil) waitUntil(cache.put(request, res.clone()));
    return res;
  }

  try {
    const upstream = await fetch(UPSTREAM, { headers: { accept: 'application/json' } });
    const body = await upstream.text();
    await redis(env, 'SET', CACHE_KEY, body, 'EX', TTL);
    const res = new Response(body, { status: upstream.status, headers: HEADERS });
    if (cache && waitUntil) waitUntil(cache.put(request, res.clone()));
    return res;
  } catch {
    return new Response(JSON.stringify({ database: 'unreachable', cache: 'unreachable', api: 'unreachable' }), {
      status: 502,
      headers: { 'content-type': 'application/json', 'cache-control': 'no-store' },
    });
  }
}
