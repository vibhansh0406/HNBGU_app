// CampusOne Public Cache Worker (Cloudflare Free Tier)
// Caches STRICTLY public, non-sensitive HNBGU university-wide data in
// existing KV namespace `campusone-public-cache`.
// Never uses service_role, never requires anonymous table access (calls
// hardened public-feed RPCs), and fails closed if any row or column violates
// the explicit public allowlist.

const NARROWING_AUDIENCE_KEYS = [
  'campuses',
  'courseIds',
  'semesters',
  'sections',
  'courses',
  'years',
  'subjects',
];

const NOTICE_ALLOWED_KEYS = new Set([
  'id',
  'section_key',
  'title',
  'body',
  'attachment_url',
  'attachment_type',
  'is_pinned',
  'is_hidden',
  'category',
  'priority',
  'is_official',
  'author_name',
  'created_at',
  'source_url',
  'source_origin',
  'audience',
]);

const CALENDAR_ALLOWED_KEYS = new Set([
  'id',
  'source_key',
  'source_document_key',
  'title',
  'description',
  'event_date',
  'event_type',
  'course_code',
  'course_name',
  'semester',
  'audience',
  'source_url',
  'source_page_url',
  'confidence',
  'is_official',
  'updated_at',
]);

const ALLOWED_DATASETS = {
  notices: {
    versionKey: 'meta:version:notices',
    dataPrefix: 'public:notices:validated-v',
    originQuery: '/rest/v1/rpc/campusone_public_notices?p_limit=100',
    allowedKeys: NOTICE_ALLOWED_KEYS,
    kind: 'notices',
  },
  calendar: {
    versionKey: 'meta:version:calendar',
    dataPrefix: 'public:calendar:validated-v',
    originQuery: '/rest/v1/rpc/campusone_public_academic_calendar?p_limit=200',
    allowedKeys: CALENDAR_ALLOWED_KEYS,
    kind: 'calendar',
  },
};

const ORIGIN_TIMEOUT_MS = 8000;
const MIN_TTL_SECONDS = 60;
const MAX_TTL_SECONDS = 3600;
const MAX_KV_TTL_SECONDS = 7200;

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

function clampTtl(rawTtl) {
  const parsed = parseInt(rawTtl || '300', 10);
  if (!Number.isFinite(parsed)) return 300;
  return Math.max(MIN_TTL_SECONDS, Math.min(MAX_TTL_SECONDS, parsed));
}

function buildCacheHeaders(etag, ttl, cacheStatus, version) {
  const maxAge = Math.min(60, ttl);
  const swr = Math.min(300, ttl);
  return {
    etag,
    'cache-control': `public, max-age=${maxAge}, s-maxage=${ttl}, stale-while-revalidate=${swr}`,
    'x-campusone-cache': cacheStatus,
    'x-campusone-cache-version': version,
  };
}

function etagMatches(ifNoneMatch, etag) {
  if (!ifNoneMatch) return false;
  return ifNoneMatch
    .split(',')
    .some((t) => t.trim().replace(/^W\//, '') === etag);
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
  let h = 0x811c9dc5;
  for (let i = 0; i < text.length; i++) {
    h ^= text.charCodeAt(i);
    h = Math.imul(h, 0x01000193);
  }
  return `"${(h >>> 0).toString(16)}"`;
}

async function timingSafeEqualSecret(a, b) {
  if (typeof a !== 'string' || typeof b !== 'string' || !a || !b) return false;
  const subtle = globalThis.crypto && globalThis.crypto.subtle;
  if (subtle) {
    const enc = new TextEncoder();
    const [ha, hb] = await Promise.all([
      subtle.digest('SHA-256', enc.encode(a)),
      subtle.digest('SHA-256', enc.encode(b)),
    ]);
    const va = new Uint8Array(ha);
    const vb = new Uint8Array(hb);
    let diff = 0;
    for (let i = 0; i < va.length; i++) diff |= va[i] ^ vb[i];
    return diff === 0;
  }
  const len = Math.max(a.length, b.length);
  let diff = a.length ^ b.length;
  for (let i = 0; i < len; i++) {
    diff |= (a.charCodeAt(i) || 0) ^ (b.charCodeAt(i) || 0);
  }
  return diff === 0;
}

function isServiceRoleJwt(key) {
  const parts = String(key || '').split('.');
  if (parts.length !== 3) return false;
  try {
    const b64 = parts[1].replace(/-/g, '+').replace(/_/g, '/');
    const pad = b64.length % 4 === 0 ? '' : '='.repeat(4 - (b64.length % 4));
    const json = atob(b64 + pad);
    const payload = JSON.parse(json);
    return payload && payload.role === 'service_role';
  } catch {
    return false;
  }
}

function isPublicAudience(audience) {
  if (!audience || typeof audience !== 'object' || Array.isArray(audience)) return false;
  if (audience.isEntireUniversity !== true) return false;
  for (const key of NARROWING_AUDIENCE_KEYS) {
    const val = audience[key];
    if (val === undefined || val === null) continue;
    if (!Array.isArray(val) || val.length > 0) return false;
  }
  return true;
}

function validateAndSanitizeRows(parsed, datasetCfg) {
  if (!Array.isArray(parsed)) throw new Error('Expected JSON array from origin');
  const sanitized = [];
  for (const row of parsed) {
    if (!row || typeof row !== 'object' || Array.isArray(row)) {
      throw new Error('Malformed row in origin response');
    }
    const keys = Object.keys(row);
    for (const k of keys) {
      if (!datasetCfg.allowedKeys.has(k)) {
        throw new Error(`Disallowed column rejected before KV cache write: ${k}`);
      }
    }
    if (datasetCfg.kind === 'notices') {
      if (
        row.section_key !== 'global' ||
        row.source_origin !== 'HNBGU_AUTO' ||
        row.is_hidden !== false ||
        row.is_official !== true ||
        !isPublicAudience(row.audience)
      ) {
        throw new Error('Non-public notice rejected before KV cache write');
      }
    } else if (datasetCfg.kind === 'calendar') {
      if (
        row.is_official !== true ||
        (row.course_code && String(row.course_code).trim() !== '') ||
        (row.semester !== undefined && row.semester !== null) ||
        !isPublicAudience(row.audience)
      ) {
        throw new Error('Non-public calendar event rejected before KV cache write');
      }
    }
    // Reconstruct explicitly from the allowlist so prototype/extra keys can never enter KV.
    const clean = {};
    for (const k of datasetCfg.allowedKeys) {
      if (Object.prototype.hasOwnProperty.call(row, k)) {
        clean[k] = k === 'audience' ? { isEntireUniversity: true } : row[k];
      }
    }
    sanitized.push(clean);
  }
  return JSON.stringify(sanitized);
}

async function fetchOrigin(env, datasetCfg, fetchImpl) {
  const base = String(env.SUPABASE_URL || '').replace(/\/+$/, '');
  const anonKey = String(env.SUPABASE_ANON_KEY || '');
  if (!base || !anonKey) throw new Error('Origin not configured');
  if (!base.startsWith('https://')) throw new Error('Origin URL must use HTTPS');
  if (isServiceRoleJwt(anonKey)) throw new Error('service_role key is forbidden in public cache Worker');

  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), ORIGIN_TIMEOUT_MS);
  let res;
  try {
    res = await fetchImpl(`${base}${datasetCfg.originQuery}`, {
      method: 'GET',
      headers: {
        apikey: anonKey,
        Authorization: `Bearer ${anonKey}`,
        Accept: 'application/json',
      },
      signal: controller.signal,
    });
  } finally {
    clearTimeout(timer);
  }

  if (!res.ok) throw new Error(`Origin HTTP ${res.status}`);
  const rawText = await res.text();
  let parsed;
  try {
    parsed = JSON.parse(rawText);
  } catch {
    throw new Error('Invalid JSON from origin');
  }
  return validateAndSanitizeRows(parsed, datasetCfg);
}

export function createHandler(fetchImpl = fetch) {
  // Per-handler (per-isolate in production) single-flight miss coalescing map
  const inFlight = new Map();

  async function handlePublicGet(request, env, datasetName) {
    const cfg = ALLOWED_DATASETS[datasetName];
    if (!cfg) return jsonResponse({ error: 'Not found' }, 404, { 'cache-control': 'no-store' });

    const ttl = clampTtl(env?.PUBLIC_TTL_SECONDS);
    const kvTtl = Math.min(MAX_KV_TTL_SECONDS, ttl * 2);
    const ifNoneMatch = request.headers.get('if-none-match');
    let version = '1';
    let dataKey = `${cfg.dataPrefix}1`;
    let kvHealthy = Boolean(env?.PUBLIC_CACHE);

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
          const cacheHeaders = buildCacheHeaders(etag, ttl, 'HIT', version);
          if (etagMatches(ifNoneMatch, etag)) {
            return new Response(null, { status: 304, headers: cacheHeaders });
          }
          return jsonResponse(cachedRaw, 200, cacheHeaders);
        }
      } catch {
        kvHealthy = false;
      }
    }

    if (inFlight.has(dataKey)) {
      let coalescedBody;
      try {
        coalescedBody = await inFlight.get(dataKey);
      } catch {
        return jsonResponse({ error: 'Upstream unavailable' }, 502, {
          'cache-control': 'no-store',
          'x-campusone-cache': 'ERROR',
        });
      }
      const etag = await computeEtag(coalescedBody);
      const cacheHeaders = buildCacheHeaders(etag, ttl, 'COALESCED', version);
      if (etagMatches(ifNoneMatch, etag)) {
        return new Response(null, { status: 304, headers: cacheHeaders });
      }
      return jsonResponse(coalescedBody, 200, cacheHeaders);
    }

    const work = (async () => {
      const cleanJson = await fetchOrigin(env, cfg, fetchImpl);
      if (kvHealthy) {
        try {
          await env.PUBLIC_CACHE.put(dataKey, cleanJson, { expirationTtl: kvTtl });
        } catch {
          // Non-fatal: still return validated origin response
        }
      }
      return cleanJson;
    })();

    inFlight.set(dataKey, work);
    try {
      const body = await work;
      const etag = await computeEtag(body);
      const cacheHeaders = buildCacheHeaders(
        etag,
        ttl,
        kvHealthy ? 'MISS' : 'BYPASS-KV-UNAVAILABLE',
        version
      );
      if (etagMatches(ifNoneMatch, etag)) {
        return new Response(null, { status: 304, headers: cacheHeaders });
      }
      return jsonResponse(body, 200, cacheHeaders);
    } catch {
      return jsonResponse({ error: 'Upstream unavailable' }, 502, {
        'cache-control': 'no-store',
        'x-campusone-cache': 'ERROR',
      });
    } finally {
      inFlight.delete(dataKey);
    }
  }

  async function handleInvalidate(request, env) {
    const secret = String(env?.CACHE_INVALIDATE_KEY || '');
    const auth = request.headers.get('authorization') || '';
    const token = auth.startsWith('Bearer ') ? auth.slice(7) : '';
    if (!secret || !(await timingSafeEqualSecret(token, secret))) {
      return jsonResponse({ error: 'Unauthorized' }, 401, { 'cache-control': 'no-store' });
    }
    const url = new URL(request.url);
    const target = url.searchParams.get('dataset') || 'notices';
    const cfg = ALLOWED_DATASETS[target];
    if (!cfg) return jsonResponse({ error: 'Invalid dataset' }, 400, { 'cache-control': 'no-store' });
    if (!env?.PUBLIC_CACHE) {
      return jsonResponse({ error: 'Cache unavailable' }, 503, { 'cache-control': 'no-store' });
    }

    try {
      const cur = parseInt((await env.PUBLIC_CACHE.get(cfg.versionKey)) || '1', 10) || 1;
      const next = String(cur + 1);
      await env.PUBLIC_CACHE.put(cfg.versionKey, next);
      return jsonResponse({ ok: true, dataset: target, version: next }, 200, {
        'cache-control': 'no-store',
      });
    } catch {
      return jsonResponse({ error: 'Cache unavailable' }, 503, { 'cache-control': 'no-store' });
    }
  }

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
        return handlePublicGet(request, env, 'notices');
      }
      if (request.method === 'GET' && url.pathname === '/v1/public/calendar') {
        return handlePublicGet(request, env, 'calendar');
      }
      if (request.method === 'POST' && url.pathname === '/v1/public/invalidate') {
        return handleInvalidate(request, env);
      }
      return jsonResponse({ error: 'Not found' }, 404, { 'cache-control': 'no-store' });
    },
  };
}

export default createHandler();
