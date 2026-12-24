// GET /api/version — proxies GitHub latest release, edge-cached (Cache API L1 +
// Upstash Redis L2). Falls back to a hardcoded version if GitHub is unavailable.
import { redis } from '../_lib/redis.js';

const FALLBACK_VERSION = 'v1.3.0';
const FALLBACK_APK_URL = 'https://github.com/vibhansh0406/HNBGU_app/releases/latest';
const TTL = 3600;
const CACHE_KEY = 'cache:version';
const HEADERS = {
  'Content-Type': 'application/json',
  'Cache-Control': 'public, max-age=300, s-maxage=3600, stale-while-revalidate=86400',
};

const reply = (body) => new Response(body, { headers: HEADERS });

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

  let body = '';
  try {
    const res = await fetch('https://api.github.com/repos/vibhansh0406/HNBGU_app/releases/latest', {
      headers: { Accept: 'application/vnd.github+json', 'User-Agent': 'CampusOne-Website' },
    });
    if (res.ok) {
      const data = await res.json();
      const apk = Array.isArray(data.assets)
        ? data.assets.find((a) => typeof a?.name === 'string' && a.name.toLowerCase().endsWith('.apk'))
        : null;
      body = JSON.stringify({
        status: 'success',
        version: data.tag_name || FALLBACK_VERSION,
        apkUrl: (apk && apk.browser_download_url) || FALLBACK_APK_URL,
        publishedAt: data.published_at || '',
      });
    }
  } catch {
    /* fall through to fallback */
  }

  if (!body) {
    body = JSON.stringify({
      status: 'success',
      version: FALLBACK_VERSION,
      apkUrl: FALLBACK_APK_URL,
      publishedAt: '',
      source: 'fallback',
    });
  }

  await redis(env, 'SET', CACHE_KEY, body, 'EX', TTL);
  const res = reply(body);
  if (cache && waitUntil) waitUntil(cache.put(request, res.clone()));
  return res;
}
