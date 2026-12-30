// GET /api/health — lightweight health probe (DB, cache, api).
import { sbCount } from '../../_lib/telegram.js';
import { redis, redisConfigured } from '../../_lib/redis.js';

const json = (obj, status = 200) =>
  new Response(JSON.stringify(obj), { status, headers: { 'content-type': 'application/json', 'cache-control': 'no-store' } });

export async function onRequestGet(context) {
  const { env } = context;
  const dbCount = await sbCount(env, 'platform_settings');
  const db = dbCount !== null;
  let cache = 'n/a';
  if (redisConfigured(env)) cache = (await redis(env, 'PING')) === 'PONG' ? 'up' : 'down';
  const ok = db && cache !== 'down';
  return json(
    { ok, database: db ? 'up' : 'down', cache, api: 'up', checked_at: new Date().toISOString() },
    ok ? 200 : 503,
  );
}

export async function onRequest(context) {
  if (context.request.method !== 'GET') return json({ ok: false }, 405);
  return onRequestGet(context);
}
