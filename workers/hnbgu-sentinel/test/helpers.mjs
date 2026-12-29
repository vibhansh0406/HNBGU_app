import { generateKeyPairSync } from "node:crypto";

export const MINUTE = 60 * 1000;
export const NOW = 1798500000000; // 2026-12-29T00:40:00Z

export const quietLog = { info() {}, warn() {}, error() {} };

export function makeRsaPkcs1Key() {
  const { privateKey, publicKey } = generateKeyPairSync("rsa", {
    modulusLength: 2048,
    publicKeyEncoding: { type: "spki", format: "pem" },
    privateKeyEncoding: { type: "pkcs1", format: "pem" },
  });
  return { privateKeyPem: privateKey, publicKeyPem: publicKey };
}

export class FakeKV {
  constructor(initial = {}) {
    this.store = new Map(Object.entries(initial));
    this.puts = [];
    this.deletes = [];
  }

  async get(key, type) {
    const raw = this.store.get(key);
    if (raw === undefined) return null;
    return type === "json" ? JSON.parse(raw) : raw;
  }

  async put(key, value, options) {
    this.store.set(key, String(value));
    this.puts.push({ key, value: String(value), options });
  }

  async delete(key) {
    this.store.delete(key);
    this.deletes.push(key);
  }

  json(key) {
    const raw = this.store.get(key);
    return raw === undefined ? null : JSON.parse(raw);
  }
}

export function makeEnv(overrides = {}) {
  return {
    SUPABASE_URL: "https://project.supabase.co",
    SUPABASE_SERVICE_ROLE_KEY: "service-role-key",
    GITHUB_REPO: "vibhansh0406/HNBGU_app",
    GITHUB_REF: "main",
    GITHUB_WORKFLOW_FILE: "hnbgu-monitor.yml",
    GITHUB_DISPATCH_TOKEN: "pat-token",
    OWNER_CHAT_ID: "7374511203",
    TELEGRAM_BOT_TOKEN: "telegram-token",
    ...overrides,
  };
}

function jsonResponse(value, status = 200) {
  return new Response(JSON.stringify(value), {
    status,
    headers: { "content-type": "application/json" },
  });
}

export const DEFAULT_PAGE_BODY = "<html><body>listing</body></html>";
export const DEFAULT_PAGE_ETAG = '"base-1"';
export const DEFAULT_PAGE_LAST_MODIFIED = "Mon, 01 Dec 2026 00:00:00 GMT";

export function makeHarness({ env = makeEnv(), kv = new FakeKV(), pages = {} } = {}) {
  const h = {
    env,
    kv,
    paused: false,
    runs: [],
    supabaseFail: false,
    pages: { ...pages },
    dispatchStatuses: [],
    dispatchStatus: 204,
    alertStatus: 200,
    calls: [],
    pageCalls: [],
    dispatchCalls: [],
    alertCalls: [],
    fetch: null,
  };

  h.fetch = async (input, init = {}) => {
    const url = typeof input === "string" ? input : input.url;
    const method = (init.method || "GET").toUpperCase();
    const headers = new Headers(init.headers || {});
    const call = { url, method, headers, body: init.body ? String(init.body) : null };
    h.calls.push(call);
    const parsed = new URL(url);

    if (parsed.pathname === "/rest/v1/rpc/service_monitor_state") {
      if (h.supabaseFail) return new Response("unavailable", { status: 503 });
      return jsonResponse({ paused: h.paused, drafts_paused: false });
    }
    if (parsed.pathname === "/rest/v1/hnbgu_monitor_runs") {
      if (h.supabaseFail) return new Response("unavailable", { status: 503 });
      return jsonResponse(h.runs);
    }
    if (parsed.hostname === "www.hnbgu.ac.in" || parsed.hostname === "hnbgu.ac.in") {
      h.pageCalls.push(call);
      const page = h.pages[url] || {
        body: DEFAULT_PAGE_BODY,
        etag: DEFAULT_PAGE_ETAG,
        lastModified: DEFAULT_PAGE_LAST_MODIFIED,
      };
      if (page.error) throw new TypeError(page.error);
      if (page.status) {
        return new Response(page.body ?? "", { status: page.status, headers: page.headers || {} });
      }
      if (headers.get("if-none-match") && headers.get("if-none-match") === page.etag) {
        return new Response(null, { status: 304 });
      }
      const out = { "content-type": "text/html; charset=utf-8" };
      if (page.etag) out.etag = page.etag;
      if (page.lastModified) out["last-modified"] = page.lastModified;
      return new Response(page.body, { status: 200, headers: out });
    }
    if (parsed.hostname === "api.github.com" && method === "POST" && url.includes("/dispatches")) {
      h.dispatchCalls.push({
        url,
        method,
        headers,
        body: init.body ? JSON.parse(String(init.body)) : null,
      });
      const status = h.dispatchStatuses.length ? h.dispatchStatuses.shift() : h.dispatchStatus;
      return new Response(status === 204 ? null : "github error", { status });
    }
    if (parsed.hostname === "api.telegram.org") {
      h.alertCalls.push({
        url,
        method,
        headers,
        body: init.body ? JSON.parse(String(init.body)) : null,
      });
      return jsonResponse({ ok: h.alertStatus < 300 }, h.alertStatus);
    }
    throw new Error(`Unexpected fetch: ${method} ${url}`);
  };

  return h;
}

export function runRecord({ status = "SUCCESS", startedAt, heartbeatAt = startedAt + 5 * MINUTE } = {}) {
  return { status, started_at: startedAt, heartbeat_at: heartbeatAt };
}
