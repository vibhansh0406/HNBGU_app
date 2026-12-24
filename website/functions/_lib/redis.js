// Minimal Upstash Redis REST client (free tier, no card). When the env vars are
// absent every helper returns null and callers fall back to local behaviour.
export const redisConfigured = (env) =>
  Boolean(env && env.UPSTASH_REDIS_REST_URL && env.UPSTASH_REDIS_REST_TOKEN);

const base = (env) => String(env.UPSTASH_REDIS_REST_URL).replace(/\/$/, '');

async function call(env, path, body) {
  try {
    const res = await fetch(base(env) + path, {
      method: 'POST',
      headers: {
        Authorization: `Bearer ${env.UPSTASH_REDIS_REST_TOKEN}`,
        'content-type': 'application/json',
      },
      body: JSON.stringify(body),
    });
    if (!res.ok) return null;
    return await res.json().catch(() => null);
  } catch {
    return null;
  }
}

// Single command, e.g. redis(env, 'GET', 'key') or redis(env, 'SET', 'k', 'v', 'EX', 60).
export async function redis(env, ...command) {
  if (!redisConfigured(env)) return null;
  const data = await call(env, '', command);
  return data && 'result' in data ? data.result : null;
}

// Pipeline, e.g. redisPipeline(env, [['INCR', k], ['EXPIRE', k, 70]]).
export async function redisPipeline(env, commands) {
  if (!redisConfigured(env)) return null;
  const data = await call(env, '/pipeline', commands);
  return Array.isArray(data) ? data.map((x) => (x && 'result' in x ? x.result : null)) : null;
}
