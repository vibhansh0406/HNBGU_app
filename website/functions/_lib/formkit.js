// Shared helpers for the public form endpoints (submission contract mirrors
// the previous Vercel handlers: honeypot + minimum-fill-time, duplicate
// detection, {status:'success'|'duplicate'|'error'} JSON responses).
import { redisConfigured, redisPipeline } from './redis.js';

export const EMAIL_RE =
  /^[A-Z0-9.!#$%&'*+/=?^_`{|}~-]+@[A-Z0-9](?:[A-Z0-9-]{0,61}[A-Z0-9])?(?:\.[A-Z0-9](?:[A-Z0-9-]{0,61}[A-Z0-9])?)*\.[A-Z]{2,}$/i;

export function normalizeContact(value) {
  const v = String(value ?? '').trim();
  if (EMAIL_RE.test(v)) return v.toLowerCase();
  const digits = v.replace(/[ ().-]/g, '');
  const m = digits.match(/^(?:\+?91)?([6-9]\d{9})$/);
  return m ? '+91' + m[1] : '';
}

export const s = (v, max) => String(v ?? '').trim().slice(0, max);

export const arr = (v, maxItems, maxLen) =>
  Array.isArray(v)
    ? v.filter((x) => typeof x === 'string').map((x) => x.trim().slice(0, maxLen)).filter(Boolean).slice(0, maxItems)
    : [];

export function json(obj, status = 200) {
  return new Response(JSON.stringify(obj), {
    status,
    headers: { 'content-type': 'application/json', 'cache-control': 'no-store' },
  });
}

export const invalid = () => json({ status: 'error', message: 'Invalid form submission. Please try again.' }, 400);
export const failed = () =>
  json({ status: 'error', message: 'Could not confirm submission. Please check your details and try again.' }, 500);
export const duplicate = (message) => json({ status: 'duplicate', message }, 409);

// Distributed fixed-window limit (5 submissions / minute / IP) via Upstash Redis
// when configured, so it holds across isolates. Falls back to a best-effort
// per-isolate limiter when Redis is not configured or unreachable.
const hits = new Map();
function memoryLimited(ip) {
  const now = Date.now();
  const fresh = (hits.get(ip) || []).filter((t) => now - t < 60000);
  fresh.push(now);
  hits.set(ip, fresh);
  if (hits.size > 5000) {
    for (const [k, v] of hits) if (!v.some((t) => t >= now - 60000)) hits.delete(k);
  }
  return fresh.length > 5;
}
export async function rateLimited(env, ip) {
  if (redisConfigured(env)) {
    const window = Math.floor(Date.now() / 60000);
    const key = `rl:${ip}:${window}`;
    const out = await redisPipeline(env, [['INCR', key], ['EXPIRE', key, 70]]);
    if (out && typeof out[0] === 'number') return out[0] > 5;
  }
  return memoryLimited(ip);
}

export async function supabase(env, path, opts = {}) {
  const base = String(env.SUPABASE_URL || '').replace(/\/$/, '');
  return fetch(`${base}/rest/v1/${path}`, {
    method: opts.method || 'GET',
    headers: {
      apikey: env.SUPABASE_SERVICE_ROLE_KEY,
      Authorization: `Bearer ${env.SUPABASE_SERVICE_ROLE_KEY}`,
      'Content-Type': 'application/json',
      Prefer: 'return=representation',
      ...(opts.headers || {}),
    },
    body: opts.body,
  });
}

/**
 * Common guard chain. Returns { body } on success or { error: Response }.
 * Mirrors the client-side honeypot + 1400ms minimum fill time server-side.
 */
export async function guard(request, env) {
  if (!env.SUPABASE_URL || !env.SUPABASE_SERVICE_ROLE_KEY) return { error: failed() };
  // Same-origin only. Browsers omit Origin on some same-origin form posts, so
  // reject only an explicit foreign Origin rather than requiring one.
  const origin = request.headers.get('origin');
  const allowedOrigin =
    origin === 'https://campusonehnbgu.pages.dev' ||
    origin === 'http://localhost:8788' ||
    origin === 'http://127.0.0.1:8788';
  if (origin && !allowedOrigin) return { error: invalid() };
  const ip = request.headers.get('cf-connecting-ip') || 'unknown';
  if (await rateLimited(env, ip)) {
    return { error: json({ status: 'error', message: 'Too many attempts. Please try again in a minute.' }, 429) };
  }
  const len = Number(request.headers.get('content-length') || 0);
  if (len > 32768) return { error: invalid() };
  let body;
  try {
    body = await request.json();
  } catch {
    return { error: invalid() };
  }
  if (!body || typeof body !== 'object' || Array.isArray(body)) return { error: invalid() };
  if (typeof body.website === 'string' && body.website.trim()) return { error: invalid() };
  const started = Number(body.formStartedAt);
  const elapsed = Date.now() - started;
  if (!Number.isFinite(started) || elapsed < 1400 || elapsed > 86400000) return { error: invalid() };
  return { body };
}

export async function findBy(env, table, column, value) {
  const res = await supabase(env, `${table}?select=id&${column}=eq.${encodeURIComponent(value)}&limit=1`);
  if (!res.ok) return null;
  const rows = await res.json().catch(() => []);
  return Array.isArray(rows) && rows.length > 0 ? rows[0] : null;
}

export async function insertRow(env, table, row) {
  const res = await supabase(env, table, { method: 'POST', body: JSON.stringify(row) });
  if (res.ok) return { ok: true };
  const text = await res.text().catch(() => '');
  if (text.includes('23505') || text.includes('duplicate key')) return { duplicate: true };
  return { ok: false };
}
