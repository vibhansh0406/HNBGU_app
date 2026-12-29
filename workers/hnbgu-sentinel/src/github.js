const API_BASE = "https://api.github.com";
export const TOKEN_CACHE_KEY = "sentinel:github-token:v1";
const TOKEN_REFRESH_MARGIN_MS = 5 * 60 * 1000;
const REQUEST_TIMEOUT_MS = 15000;
const API_HEADERS = {
  Accept: "application/vnd.github+json",
  "X-GitHub-Api-Version": "2022-11-28",
  "User-Agent": "campusone-hnbgu-sentinel",
};
const PKCS8_RSA_ALGORITHM_ID = new Uint8Array([
  0x30, 0x0d, 0x06, 0x09, 0x2a, 0x86, 0x48, 0x86, 0xf7, 0x0d, 0x01, 0x01, 0x01, 0x05, 0x00,
]);

function requireRepo(env) {
  const repo = String(env.GITHUB_REPO || "").trim();
  if (!/^[A-Za-z0-9_.-]+\/[A-Za-z0-9_.-]+$/.test(repo)) {
    throw new Error("GITHUB_REPO must be an owner/repo identifier");
  }
  return repo;
}

function concatBytes(...arrays) {
  const total = arrays.reduce((sum, part) => sum + part.length, 0);
  const out = new Uint8Array(total);
  let offset = 0;
  for (const part of arrays) {
    out.set(part, offset);
    offset += part.length;
  }
  return out;
}

function derLength(length) {
  if (length < 0x80) return Uint8Array.of(length);
  const bytes = [];
  for (let value = length; value > 0; value = Math.floor(value / 256)) {
    bytes.unshift(value & 0xff);
  }
  return Uint8Array.of(0x80 | bytes.length, ...bytes);
}

export function wrapPkcs1InPkcs8(pkcs1Der) {
  const version = Uint8Array.of(0x02, 0x01, 0x00);
  const privateKey = concatBytes(Uint8Array.of(0x04), derLength(pkcs1Der.length), pkcs1Der);
  const body = concatBytes(version, PKCS8_RSA_ALGORITHM_ID, privateKey);
  return concatBytes(Uint8Array.of(0x30), derLength(body.length), body);
}

function decodePem(pem) {
  const normalized = String(pem || "").replace(/\\n/g, "\n").trim();
  const match = normalized.match(/-----BEGIN ([A-Z0-9 ]+)-----([\s\S]+?)-----END \1-----/);
  if (!match) throw new Error("GitHub App private key is not a valid PEM");
  const label = match[1];
  const base64 = match[2].replace(/\s+/g, "");
  if (!base64) throw new Error("GitHub App private key PEM is empty");
  const binary = atob(base64);
  const der = new Uint8Array(binary.length);
  for (let index = 0; index < binary.length; index += 1) {
    der[index] = binary.charCodeAt(index);
  }
  return { label, der };
}

async function importPrivateKey(pem) {
  const { label, der } = decodePem(pem);
  let pkcs8;
  if (label === "RSA PRIVATE KEY") {
    pkcs8 = wrapPkcs1InPkcs8(der);
  } else if (label === "PRIVATE KEY") {
    pkcs8 = der;
  } else {
    throw new Error(`Unsupported GitHub App private key PEM label: ${label}`);
  }
  return crypto.subtle.importKey(
    "pkcs8",
    pkcs8,
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["sign"],
  );
}

function base64UrlFromBytes(bytes) {
  let binary = "";
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

function base64UrlFromText(text) {
  return base64UrlFromBytes(new TextEncoder().encode(text));
}

export async function createAppJwt({ appId, privateKeyPem, nowSec }) {
  if (!appId) throw new Error("GITHUB_APP_ID is required");
  if (!privateKeyPem) throw new Error("GITHUB_APP_PRIVATE_KEY is required");
  const issuedAt = Math.floor(nowSec) - 60;
  const header = base64UrlFromText(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const payload = base64UrlFromText(JSON.stringify({
    iat: issuedAt,
    exp: Math.floor(nowSec) + 540,
    iss: String(appId),
  }));
  const signingInput = `${header}.${payload}`;
  const key = await importPrivateKey(privateKeyPem);
  const signature = await crypto.subtle.sign(
    "RSASSA-PKCS1-v1_5",
    key,
    new TextEncoder().encode(signingInput),
  );
  return `${signingInput}.${base64UrlFromBytes(new Uint8Array(signature))}`;
}

async function githubError(prefix, response) {
  let detail = "";
  try {
    detail = (await response.text()).replace(/\s+/g, " ").trim().slice(0, 200);
  } catch {
    detail = "";
  }
  const error = new Error(`${prefix}: HTTP ${response.status}${detail ? ` (${detail})` : ""}`);
  error.status = response.status;
  return error;
}

function cachedTokenIsUsable(cached, nowMs) {
  return Boolean(
    cached
    && typeof cached.token === "string"
    && typeof cached.expiresAtMs === "number"
    && cached.expiresAtMs - TOKEN_REFRESH_MARGIN_MS > nowMs,
  );
}

export async function getInstallationToken({
  env,
  kv,
  fetchImpl = fetch,
  nowMs = Date.now(),
  forceRefresh = false,
}) {
  const hasAppCredentials = Boolean(env.GITHUB_APP_ID && env.GITHUB_APP_PRIVATE_KEY);
  if (!hasAppCredentials) {
    if (env.GITHUB_DISPATCH_TOKEN) return env.GITHUB_DISPATCH_TOKEN;
    throw new Error(
      "GitHub credentials are not configured (GITHUB_APP_ID/GITHUB_APP_PRIVATE_KEY or GITHUB_DISPATCH_TOKEN)",
    );
  }
  const repo = requireRepo(env);
  const cached = kv ? await kv.get(TOKEN_CACHE_KEY, "json") : null;
  if (!forceRefresh && cachedTokenIsUsable(cached, nowMs)) return cached.token;
  if (forceRefresh && kv) await kv.delete(TOKEN_CACHE_KEY);

  const jwt = await createAppJwt({
    appId: env.GITHUB_APP_ID,
    privateKeyPem: env.GITHUB_APP_PRIVATE_KEY,
    nowSec: Math.floor(nowMs / 1000),
  });
  let installationId = env.GITHUB_INSTALLATION_ID
    || (cached && cached.installationId ? String(cached.installationId) : "");
  if (!installationId) {
    const response = await fetchImpl(`${API_BASE}/repos/${repo}/installation`, {
      method: "GET",
      headers: { ...API_HEADERS, Authorization: `Bearer ${jwt}` },
      signal: AbortSignal.timeout(REQUEST_TIMEOUT_MS),
    });
    if (!response.ok) throw await githubError("GitHub installation lookup failed", response);
    const body = await response.json();
    installationId = body && body.id ? String(body.id) : "";
    if (!installationId) throw new Error("GitHub installation response did not include an id");
  }

  const response = await fetchImpl(
    `${API_BASE}/app/installations/${encodeURIComponent(installationId)}/access_tokens`,
    {
      method: "POST",
      headers: { ...API_HEADERS, Authorization: `Bearer ${jwt}` },
      signal: AbortSignal.timeout(REQUEST_TIMEOUT_MS),
    },
  );
  if (!response.ok) throw await githubError("GitHub installation token failed", response);
  const body = await response.json();
  if (!body || typeof body.token !== "string" || !body.token) {
    throw new Error("GitHub installation token response was empty");
  }
  const expiresAtMs = Date.parse(body.expires_at || "") || nowMs + 50 * 60 * 1000;
  if (kv) {
    const ttl = Math.max(60, Math.floor((expiresAtMs - nowMs) / 1000) - TOKEN_REFRESH_MARGIN_MS / 1000);
    await kv.put(
      TOKEN_CACHE_KEY,
      JSON.stringify({ token: body.token, expiresAtMs, installationId }),
      { expirationTtl: ttl },
    );
  }
  return body.token;
}

export async function dispatchWorkflow({
  env,
  kv,
  fetchImpl = fetch,
  nowMs = Date.now(),
  mode = "production",
  origin = "worker-sentinel",
  forceRefresh = false,
}) {
  if (!["production", "diagnostic"].includes(mode)) {
    throw new Error(`Unsupported workflow dispatch mode: ${mode}`);
  }
  const repo = requireRepo(env);
  const ref = env.GITHUB_REF || "main";
  const workflowFile = env.GITHUB_WORKFLOW_FILE || "hnbgu-monitor.yml";
  const url = `${API_BASE}/repos/${repo}/actions/workflows/${encodeURIComponent(workflowFile)}/dispatches`;
  const body = JSON.stringify({ ref, inputs: { mode, origin } });

  let token = await getInstallationToken({ env, kv, fetchImpl, nowMs, forceRefresh });
  const send = (candidate) => fetchImpl(url, {
    method: "POST",
    headers: {
      ...API_HEADERS,
      Authorization: `Bearer ${candidate}`,
      "Content-Type": "application/json",
    },
    body,
    signal: AbortSignal.timeout(REQUEST_TIMEOUT_MS),
  });

  let response = await send(token);
  const usingApp = Boolean(env.GITHUB_APP_ID && env.GITHUB_APP_PRIVATE_KEY);
  if (response.status === 401 && usingApp && !forceRefresh) {
    token = await getInstallationToken({ env, kv, fetchImpl, nowMs, forceRefresh: true });
    response = await send(token);
  }
  if (response.status !== 204) {
    throw await githubError("GitHub workflow dispatch failed", response);
  }
  return { accepted: true, status: 204 };
}
