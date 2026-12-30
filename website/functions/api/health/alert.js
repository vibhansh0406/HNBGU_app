// POST /api/health/alert?key=... — uptime check; alerts Telegram when DB or cache
// is down. Deduped via Redis (one alert per 30 min). Scheduled by QStash.
import { sbCount, tgSend } from '../../_lib/telegram.js';
import { redis, redisConfigured } from '../../_lib/redis.js';

const json = (obj, status = 200) =>
  new Response(JSON.stringify(obj), { status, headers: { 'content-type': 'application/json', 'cache-control': 'no-store' } });

export async function onRequestPost(context) {
  const { request, env } = context;
  const key = new URL(request.url).searchParams.get('key');
  if (!env.DIGEST_KEY || key !== env.DIGEST_KEY) return json({ ok: false }, 403);

  const db = (await sbCount(env, 'platform_settings')) !== null;
  let cacheUp = true;
  if (redisConfigured(env)) cacheUp = (await redis(env, 'PING')) === 'PONG';

  const problems = [];
  if (!db) problems.push('database');
  if (!cacheUp) problems.push('cache');
  if (problems.length === 0) return json({ ok: true });

  // Dedupe only works while Redis is up; if Redis is the thing down, alert each run.
  let alert = true;
  if (redisConfigured(env) && cacheUp) {
    const set = await redis(env, 'SET', 'alert:down', '1', 'EX', 1800, 'NX');
    alert = set === 'OK';
  }
  if (alert) {
    await tgSend(env, `⚠️ CampusOne health: ${problems.join(', ')} down at ${new Date().toISOString()}`);
  }
  return json({ ok: false, problems, alerted: alert });
}

export async function onRequest(context) {
  if (context.request.method !== 'POST') return json({ ok: false }, 405);
  return onRequestPost(context);
}
