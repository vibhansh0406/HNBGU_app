// GET /api/version — latest Android release, edge-cached (Cache API L1 +
// Upstash Redis L2). GitHub is the source of truth; if GitHub is unavailable
// (e.g. unauthenticated rate limit), reads platform_settings through the same
// service-role env the form endpoints use, and only then falls back to a
// hardcoded version.
import { redis } from '../_lib/redis.js';

const FALLBACK_VERSION = 'v1.4.2';
const FALLBACK_APK_URL = 'https://github.com/vibhansh0406/HNBGU_app/releases/download/v1.4.2/CampusOne-v1.4.2.apk';
const RELEASE_PREFIX = 'https://github.com/vibhansh0406/HNBGU_app/releases/';
const TTL = 3600;
const CACHE_KEY = 'cache:version:standard-apk-v3';
const HEADERS = {
  'Content-Type': 'application/json',
  'Cache-Control': 'public, max-age=300, s-maxage=3600, stale-while-revalidate=86400',
};

const reply = (body) => new Response(body, { headers: HEADERS });

async function fromGitHub() {
  try {
    const res = await fetch('https://api.github.com/repos/vibhansh0406/HNBGU_app/releases/latest', {
      headers: { Accept: 'application/vnd.github+json', 'User-Agent': 'CampusOne-Website' },
    });
    if (!res.ok) return null;
    const data = await res.json();
    const apk = Array.isArray(data.assets)
      ? data.assets.find((a) => a?.name === `CampusOne-${data.tag_name}.apk`)
      : null;
    if (!apk || apk.browser_download_url !== RELEASE_PREFIX + 'download/' + data.tag_name + '/' + apk.name) return null;
    return {
      status: 'success',
      version: data.tag_name || FALLBACK_VERSION,
      apkUrl: (apk && apk.browser_download_url) || FALLBACK_APK_URL,
      publishedAt: data.published_at || '',
    };
  } catch {
    return null;
  }
}

async function fromPlatformSettings(env) {
  const base = String((env && env.SUPABASE_URL) || '').replace(/\/$/, '');
  const key = env && env.SUPABASE_SERVICE_ROLE_KEY;
  if (!base || !key) return null;
  try {
    const res = await fetch(
      `${base}/rest/v1/platform_settings?id=eq.global&select=latest_version_name,update_url,updated_at`,
      { headers: { apikey: key, Authorization: `Bearer ${key}`, Accept: 'application/json' } }
    );
    if (!res.ok) return null;
    const rows = await res.json();
    const row = Array.isArray(rows) ? rows[0] : null;
    const name = row ? String(row.latest_version_name || '').trim() : '';
    const apkUrl = row ? String(row.update_url || '').trim() : '';
    if (!name || !apkUrl.startsWith(RELEASE_PREFIX)) return null;
    const ms = Number(row.updated_at);
    return {
      status: 'success',
      version: name.startsWith('v') ? name : `v${name}`,
      apkUrl,
      publishedAt: Number.isFinite(ms) && ms > 0 ? new Date(ms).toISOString() : '',
      source: 'settings',
    };
  } catch {
    return null;
  }
}

export async function onRequest(context) {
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
    const res = reply(cached);
    if (cache && waitUntil) waitUntil(cache.put(request, res.clone()));
    return res;
  }

  const found = (await fromGitHub()) || (await fromPlatformSettings(env));
  const body = JSON.stringify(
    found || {
      status: 'success',
      version: FALLBACK_VERSION,
      apkUrl: FALLBACK_APK_URL,
      publishedAt: '',
      source: 'fallback',
    }
  );

  await redis(env, 'SET', CACHE_KEY, body, 'EX', TTL);
  const res = reply(body);
  if (cache && waitUntil) waitUntil(cache.put(request, res.clone()));
  return res;
}
