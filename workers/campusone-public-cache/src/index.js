// CampusOne Public Cache Worker (Cloudflare Free Tier)
// Caches STRICTLY public, non-sensitive HNBGU university-wide data in
// existing KV namespace `campusone-public-cache`.
// Never caches private profiles, attendance, read states, restricted notices,
// or personalized timetables.

const ALLOWED_DATASETS = {
  notices: {
    versionKey: 'meta:version:notices',
    dataPrefix: 'public:notices:validated-v',
    originQuery:
      '/rest/v1/notices?select=id,section_key,title,body,attachment_url,attachment_type,is_pinned,category,priority,is_official,author_name,created_at,source_url,source_origin,is_hidden,audience&section_key=eq.global&source_origin=eq.HNBGU_AUTO&is_hidden=eq.false&audience->>isEntireUniversity=eq.true&order=created_at.desc&limit=100',
  },
  calendar: {
    versionKey: 'meta:version:calendar',
    dataPrefix: 'public:calendar:validated-v',
    originQuery:
      '/rest/v1/academic_calendar_events?select=id,source_key,source_document_key,title,description,event_date,event_type,course_code,course_name,semester,audience,source_url,source_page_url,confidence,is_official,updated_at&audience->>isEntireUniversity=eq.true&order=event_date.asc&limit=200',
  },
};

// Per-isolate single-flight map (NOT globally coordinated across Cloudflare PoPs)
const inFlight = new Map();

function jsonResponse(body, status = 200, extraHeaders = {}) {
  return new Response(typeof body === 'string' ? body : JSON.stringify(body), {
    status,
    headers: {
      'content-type': 'application/json; charset=utf-8',
      'x-content-type-options': 'nosniff',
      'referrer-policy': 'no-referrer',
      ...extraHeaders,
    },
  });
}

async function computeEtag(text) {
  const subtle = globalThis.crypto && globalThis.crypto.subtle;
  if (subtle) {
    const buf = new TextEncoder().encode(text);
    const digest = await subtle.digest('SHA-256', buf);
    const hex = Array.from(new Uint8Array(digest))
      .map((b) => b.toString(16).padStart(2, '0'))
      .join('')
      .slice(0, 16);
    return `"${hex}"`;
  }
  // Fallback FNV-1a 64-bit hash only for runtimes without WebCrypto
  let h = 0x811c9dc5;
  for (let i = 0; i < text.length; i++) {
    h ^= text.charCodeAt(i);
    h = Math.imul(h, 0x01000193);
  }
  return `"${(h >>> 0).toString(16)}"`;
}

function timingSafeEqual(a, b) {
  if (typeof a !== 'string' || typeof b !== 'string' || a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return diff === 0;
}

async function fetchOrigin(env, datasetCfg, fetchImpl) {
  const base = String(env.SUPABASE_URL || '').replace(/\/+$/, '');
  const anonKey = String(env.SUPABASE_ANON_KEY || '');
  if (!base || !anonKey) throw new Error('Origin not configured');

  const res = await fetchImpl(`${base}${datasetCfg.originQuery}`, {
    headers: {
      apikey: anonKey,
      Authorization: `Bearer ${anonKey}`,
      Accept: 'application/json',
    },
  });
  if (!res.ok) throw new Error(`Origin HTTP ${res.status}`);
  const rawText = await res.text();
  // Fail-closed public-eligibility validation: never cache restricted, hidden, or
  // non-official notices in public KV even if upstream filters regress.
  let parsed;
  try {
    parsed = JSON.parse(rawText);
  } catch {
    throw new Error('Invalid JSON from origin');
  }
  if (!Array.isArray(parsed)) throw new Error('Expected JSON array from origin');
  for (const row of parsed) {
    if (!row || typeof row !== 'object') throw new Error('Malformed row in origin response');
    if (datasetCfg.versionKey.endsWith(':notices')) {
      if (row.section_key !== 'global' || row.source_origin !== 'HNBGU_AUTO' || row.is_hidden !== false || row.audience?.isEntireUniversity !== true) {
        throw new Error('Non-public notice rejected before KV cache write');
      }
    } else if (datasetCfg.versionKey.endsWith(':calendar')) {
      if (row.is_hidden === true || (row.section_key && row.section_key !== 'global')) {
        throw new Error('Non-public calendar event rejected before KV cache write');
      }
      if (row.audience?.isEntireUniversity !== true || row.is_official !== true) {
        throw new Error('Restricted-audience calendar event rejected before KV cache write');
      }
    }
  }
  return rawText;
}

async function handlePublicGet(request, env, datasetName, fetchImpl) {
  const cfg = ALLOWED_DATASETS[datasetName];
  if (!cfg) return jsonResponse({ error: 'Not found' }, 404);

  const ttl = Math.max(60, Math.min(3600, parseInt(env.PUBLIC_TTL_SECONDS || '300', 10) || 300));
  const ifNoneMatch = request.headers.get('if-none-match');
  let version = '1';
  let dataKey = `${cfg.dataPrefix}1`;
  let kvHealthy = Boolean(env.PUBLIC_CACHE);

  if (kvHealthy) {
    try {
      const storedVersion = await env.PUBLIC_CACHE.get(cfg.versionKey);
      if (storedVersion && /^\d+$/.test(storedVersion)) {
        version = storedVersion;
        dataKey = `${cfg.dataPrefix}${version}`;
      }
      const cachedRaw = await env.PUBLIC_CACHE.get(dataKey);
      if (cachedRaw) {
        const etag = await computeEtag(cachedRaw);
        const cacheHeaders = {
          etag,
          'cache-control': `public, max-age=60, s-maxage=${ttl}, stale-while-revalidate=300`,
          'x-campusone-cache': 'HIT',
          'x-campusone-cache-version': version,
        };
        if (ifNoneMatch && ifNoneMatch.split(',').some((t) => t.trim().replace(/^W\//, '') === etag)) {
          return new Response(null, { status: 304, headers: cacheHeaders });
        }
        return jsonResponse(cachedRaw, 200, cacheHeaders);
      }
    } catch (_) {
      kvHealthy = false;
    }
  }

  // Per-isolate single-flight miss coalescing
  if (inFlight.has(dataKey)) {
    let coalescedBody;
    try {
      coalescedBody = await inFlight.get(dataKey);
    } catch {
      return jsonResponse({ error: 'Upstream unavailable' }, 502, { 'cache-control': 'no-store' });
    }
    const etag = await computeEtag(coalescedBody);
    return jsonResponse(coalescedBody, 200, {
      etag,
      'cache-control': 'public, max-age=60, stale-while-revalidate=300',
      'x-campusone-cache': 'COALESCED',
      'x-campusone-cache-version': version,
    });
  }

  const work = (async () => {
    const raw = await fetchOrigin(env, cfg, fetchImpl);
    if (kvHealthy) {
      try {
        await env.PUBLIC_CACHE.put(dataKey, raw, { expirationTtl: ttl * 2 });
      } catch (_) {
        // Non-fatal: still return origin response
      }
    }
    return raw;
  })();

  inFlight.set(dataKey, work);
  try {
    const body = await work;
    const etag = await computeEtag(body);
    return jsonResponse(body, 200, {
      etag,
      'cache-control': `public, max-age=60, s-maxage=${ttl}, stale-while-revalidate=300`,
      'x-campusone-cache': kvHealthy ? 'MISS' : 'BYPASS-KV-UNAVAILABLE',
      'x-campusone-cache-version': version,
    });
  } catch (err) {
    return jsonResponse({ error: 'Upstream unavailable' }, 502, {
      'cache-control': 'no-store',
      'x-campusone-cache': 'ERROR',
    });
  } finally {
    inFlight.delete(dataKey);
  }
}

async function handleInvalidate(request, env) {
  const secret = String(env.CACHE_INVALIDATE_KEY || '');
  const auth = request.headers.get('authorization') || '';
  const token = auth.startsWith('Bearer ') ? auth.slice(7) : '';
  if (!secret || !timingSafeEqual(token, secret)) {
    return jsonResponse({ error: 'Unauthorized' }, 401, { 'cache-control': 'no-store' });
  }
  const url = new URL(request.url);
  const target = url.searchParams.get('dataset') || 'notices';
  const cfg = ALLOWED_DATASETS[target];
  if (!cfg) return jsonResponse({ error: 'Invalid dataset' }, 400);
  if (!env.PUBLIC_CACHE) return jsonResponse({ error: 'Cache unavailable' }, 503, { 'cache-control': 'no-store' });

  const cur = parseInt((await env.PUBLIC_CACHE.get(cfg.versionKey)) || '1', 10) || 1;
  const next = String(cur + 1);
  await env.PUBLIC_CACHE.put(cfg.versionKey, next);
  return jsonResponse({ ok: true, dataset: target, version: next }, 200, { 'cache-control': 'no-store' });
}

export function createHandler(fetchImpl = fetch) {
  return {
    async fetch(request, env) {
      const url = new URL(request.url);
      if (request.method === 'GET' && url.pathname === '/health') {
        return jsonResponse(
          { service: 'campusone-public-cache-worker', status: 'ok', kv_bound: Boolean(env?.PUBLIC_CACHE) },
          200,
          { 'cache-control': 'no-store' }
        );
      }
      if (request.method === 'GET' && url.pathname === '/v1/public/notices') {
        return handlePublicGet(request, env, 'notices', fetchImpl);
      }
      if (request.method === 'GET' && url.pathname === '/v1/public/calendar') {
        return handlePublicGet(request, env, 'calendar', fetchImpl);
      }
      if (request.method === 'POST' && url.pathname === '/v1/public/invalidate') {
        return handleInvalidate(request, env);
      }
      return jsonResponse({ error: 'Not found' }, 404, { 'cache-control': 'no-store' });
    },
  };
}

export default createHandler();
