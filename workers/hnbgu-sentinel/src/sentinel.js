import { dispatchWorkflow } from "./github.js";

export const STATE_KEY = "sentinel:state:v1";
export const CADENCE_MS = 20 * 60 * 1000;
export const ACTIVE_HEARTBEAT_MS = 90 * 60 * 1000;
export const HEARTBEAT_DISPATCH_MS = 90 * 60 * 1000;
const DISPATCH_COOLDOWN_MS = CADENCE_MS;
const STALE_ALERT_MS = 2 * 60 * 60 * 1000;
const STALE_AFTER_DISPATCH_MS = 15 * 60 * 1000;
const ALERT_COOLDOWN_MS = 60 * 60 * 1000;
const PAGE_TIMEOUT_MS = 20000;
const PAGE_CONCURRENCY = 3;
const SUPABASE_TIMEOUT_MS = 15000;
const PAGE_USER_AGENT = "CampusOne-HNBGU-Sentinel/1.0 (+https://campusonehnbgu.pages.dev)";

export const WATCH_PAGES = Object.freeze([
  { id: "circulars", url: "https://www.hnbgu.ac.in/notification-circulars?page=0" },
  { id: "whatsnew", url: "https://www.hnbgu.ac.in/allwhatsnew" },
  { id: "main-exam", url: "https://www.hnbgu.ac.in/main-examination" },
  { id: "professional-exam", url: "https://www.hnbgu.ac.in/index.php/professional-examination" },
  { id: "academic-calendar", url: "https://www.hnbgu.ac.in/index.php/academic-calendar" },
  { id: "appointment", url: "https://www.hnbgu.ac.in/appointment?page=0" },
  { id: "admission", url: "https://hnbgu.ac.in/admission-prospectus" },
]);

// Only a fully successful production run proves every changed page was ingested.
// PARTIAL means at least one source or trace step errored, so the change stays pending.
const COMPLETED_COVER_STATUSES = new Set(["SUCCESS"]);

function clipError(error) {
  const message = error && typeof error.message === "string" ? error.message : String(error);
  return message.replace(/\s+/g, " ").trim().slice(0, 300);
}

export function normalizeState(raw) {
  const state = raw && typeof raw === "object" && !Array.isArray(raw) ? raw : {};
  const urls = state.urls && typeof state.urls === "object" && !Array.isArray(state.urls)
    ? { ...state.urls }
    : {};
  return {
    urls,
    pendingSince: Number.isFinite(state.pendingSince) ? state.pendingSince : null,
    pendingUrls: Array.isArray(state.pendingUrls)
      ? state.pendingUrls.filter((value) => typeof value === "string").slice(0, 20)
      : [],
    lastDispatchAttemptAt: Number.isFinite(state.lastDispatchAttemptAt) ? state.lastDispatchAttemptAt : null,
    lastDispatchKind: typeof state.lastDispatchKind === "string" ? state.lastDispatchKind : null,
    lastDispatchError: typeof state.lastDispatchError === "string" ? state.lastDispatchError : null,
    lastAlertAt: Number.isFinite(state.lastAlertAt) ? state.lastAlertAt : null,
    lastTickAt: Number.isFinite(state.lastTickAt) ? state.lastTickAt : null,
    lastResult: state.lastResult && typeof state.lastResult === "object" ? state.lastResult : null,
  };
}

async function readState(kv) {
  const raw = await kv.get(STATE_KEY, "json");
  return normalizeState(raw);
}

async function writeState(kv, state) {
  await kv.put(STATE_KEY, JSON.stringify(state));
}

export function evaluateDispatch({ state, latestRun, nowMs }) {
  const pendingSince = state.pendingSince;
  const pendingCovered = pendingSince != null
    && latestRun != null
    && Number(latestRun.started_at) >= pendingSince
    && COMPLETED_COVER_STATUSES.has(latestRun.status);
  const pendingActive = pendingSince != null && !pendingCovered;
  const activeFresh = latestRun != null
    && latestRun.status === "RUNNING"
    && Number(latestRun.heartbeat_at) > nowMs - ACTIVE_HEARTBEAT_MS;
  const due = latestRun == null
    || (!activeFresh && Number(latestRun.started_at) <= nowMs - CADENCE_MS);
  const cooldownClear = state.lastDispatchAttemptAt == null
    || nowMs - state.lastDispatchAttemptAt >= DISPATCH_COOLDOWN_MS;
  const heartbeatDue = latestRun == null
    || Number(latestRun.started_at) <= nowMs - HEARTBEAT_DISPATCH_MS;

  let kind = null;
  let reason;
  if (!due) {
    reason = activeFresh ? "active_run" : "recent_run";
  } else if (!cooldownClear) {
    reason = "cooldown";
  } else if (pendingActive) {
    kind = "change";
    reason = "change_pending";
  } else if (heartbeatDue) {
    kind = "heartbeat";
    reason = "heartbeat_due";
  } else {
    reason = "fresh";
  }
  return { dispatch: kind != null, kind, reason, pendingCovered };
}

async function mapLimit(items, limit, mapper) {
  const results = new Array(items.length);
  let cursor = 0;
  const workers = Array.from(
    { length: Math.min(limit, items.length) },
    async () => {
      while (cursor < items.length) {
        const index = cursor;
        cursor += 1;
        results[index] = await mapper(items[index], index);
      }
    },
  );
  await Promise.all(workers);
  return results;
}

async function sha256Hex(buffer) {
  const digest = await crypto.subtle.digest("SHA-256", buffer);
  return Array.from(new Uint8Array(digest), (byte) => byte.toString(16).padStart(2, "0")).join("");
}

async function checkPage(page, previous, fetchImpl, nowMs) {
  const headers = {
    Accept: "text/html,application/xhtml+xml;q=0.9,*/*;q=0.8",
    "User-Agent": PAGE_USER_AGENT,
  };
  if (previous && previous.etag) headers["If-None-Match"] = previous.etag;
  if (previous && previous.lastModified) headers["If-Modified-Since"] = previous.lastModified;

  let response;
  try {
    response = await fetchImpl(page.url, {
      method: "GET",
      headers,
      redirect: "follow",
      signal: AbortSignal.timeout(PAGE_TIMEOUT_MS),
    });
  } catch (error) {
    return { ok: false, error: clipError(error) };
  }
  if (response.status === 304) {
    return {
      ok: true,
      changed: false,
      next: previous ? { ...previous, checkedAt: nowMs } : null,
    };
  }
  if (response.status !== 200) {
    return { ok: false, error: `HTTP ${response.status}` };
  }
  let buffer;
  try {
    buffer = await response.arrayBuffer();
  } catch (error) {
    return { ok: false, error: `body read failed: ${clipError(error)}` };
  }
  const hash = await sha256Hex(buffer);
  const next = {
    etag: response.headers.get("etag") || "",
    lastModified: response.headers.get("last-modified") || "",
    hash,
    checkedAt: nowMs,
  };
  const changed = Boolean(previous && previous.hash && previous.hash !== hash);
  return { ok: true, changed, next };
}

function supabaseBaseUrl(env) {
  const base = String(env.SUPABASE_URL || "").replace(/\/+$/, "");
  if (!base.startsWith("https://")) throw new Error("SUPABASE_URL must be an HTTPS URL");
  return base;
}

function supabaseHeaders(env) {
  const key = env.SUPABASE_SERVICE_ROLE_KEY;
  if (!key) throw new Error("SUPABASE_SERVICE_ROLE_KEY is required");
  return {
    apikey: key,
    Authorization: `Bearer ${key}`,
    "Content-Type": "application/json",
    Accept: "application/json",
  };
}

async function loadMonitorState(env, fetchImpl) {
  const base = supabaseBaseUrl(env);
  const headers = supabaseHeaders(env);
  const runsUrl = new URL(`${base}/rest/v1/hnbgu_monitor_runs`);
  runsUrl.searchParams.set("select", "status,started_at,heartbeat_at");
  runsUrl.searchParams.set("trigger_type", "in.(schedule,workflow_dispatch)");
  runsUrl.searchParams.set("order", "started_at.desc");
  runsUrl.searchParams.set("limit", "1");

  const [stateResponse, runsResponse] = await Promise.all([
    fetchImpl(`${base}/rest/v1/rpc/service_monitor_state`, {
      method: "POST",
      headers,
      body: "{}",
      signal: AbortSignal.timeout(SUPABASE_TIMEOUT_MS),
    }),
    fetchImpl(runsUrl.toString(), {
      method: "GET",
      headers,
      signal: AbortSignal.timeout(SUPABASE_TIMEOUT_MS),
    }),
  ]);

  if (!stateResponse.ok) {
    throw new Error(`monitor state HTTP ${stateResponse.status}`);
  }
  const stateJson = await stateResponse.json();
  if (!stateJson || typeof stateJson.paused !== "boolean") {
    throw new Error("Unexpected monitor state response");
  }
  if (!runsResponse.ok) {
    throw new Error(`monitor telemetry HTTP ${runsResponse.status}`);
  }
  const rows = await runsResponse.json();
  if (!Array.isArray(rows) || rows.length > 1) {
    throw new Error("Unexpected monitor telemetry response");
  }
  const latestRun = rows[0] || null;
  if (latestRun != null) {
    if (
      typeof latestRun.status !== "string"
      || !Number.isFinite(Number(latestRun.started_at))
      || !Number.isFinite(Number(latestRun.heartbeat_at))
    ) {
      throw new Error("Unexpected monitor run row");
    }
  }
  return { paused: stateJson.paused, latestRun };
}

async function maybeAlert({ env, fetchImpl, state, nowMs, log, text }) {
  if (!env.TELEGRAM_BOT_TOKEN || !env.OWNER_CHAT_ID) return false;
  if (state.lastAlertAt != null && nowMs - state.lastAlertAt < ALERT_COOLDOWN_MS) return false;
  try {
    const response = await fetchImpl(`https://api.telegram.org/bot${env.TELEGRAM_BOT_TOKEN}/sendMessage`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        chat_id: String(env.OWNER_CHAT_ID),
        text: String(text).slice(0, 1000),
        disable_web_page_preview: true,
      }),
      signal: AbortSignal.timeout(SUPABASE_TIMEOUT_MS),
    });
    if (!response.ok) throw new Error(`Telegram HTTP ${response.status}`);
    state.lastAlertAt = nowMs;
    log.warn?.("HNBGU sentinel: owner alert sent");
    return true;
  } catch (error) {
    log.error?.(`HNBGU sentinel: owner alert failed: ${clipError(error)}`);
    return false;
  }
}

export async function dispatchDiagnostic({ env, kv, fetchImpl = fetch, nowMs = Date.now() }) {
  return dispatchWorkflow({
    env,
    kv,
    fetchImpl,
    nowMs,
    mode: "diagnostic",
    origin: "manual",
    forceRefresh: true,
  });
}

export async function runScheduledTick({
  env,
  kv,
  fetchImpl = fetch,
  nowMs = Date.now(),
  log = console,
}) {
  if (!kv) throw new Error("SENTINEL_STATE KV binding is required");
  const state = await readState(kv);
  state.lastTickAt = nowMs;
  const result = {
    ok: true,
    skipped: null,
    changed: [],
    dispatched: null,
    dispatchError: null,
    pageFailures: 0,
    pagesOk: 0,
    pendingCleared: false,
    cooldown: false,
    alert: false,
  };

  try {
    if (String(env.SENTINEL_DISABLED || "").toLowerCase() === "true") {
      result.skipped = "disabled";
      state.lastResult = result;
      await writeState(kv, state);
      return result;
    }

    const { paused, latestRun } = await loadMonitorState(env, fetchImpl);
    if (paused) {
      result.skipped = "paused";
      state.lastResult = result;
      await writeState(kv, state);
      log.info?.("HNBGU sentinel: monitor paused; skipping change checks and dispatch");
      return result;
    }

    const pageResults = await mapLimit(WATCH_PAGES, PAGE_CONCURRENCY, async (page) => {
      const previous = state.urls[page.id] || null;
      const outcome = await checkPage(page, previous, fetchImpl, nowMs);
      return { page, ...outcome };
    });

    for (const entry of pageResults) {
      if (!entry.ok) {
        result.pageFailures += 1;
        log.warn?.(`HNBGU sentinel: ${entry.page.id} check failed: ${entry.error}`);
        continue;
      }
      result.pagesOk += 1;
      if (entry.next) state.urls[entry.page.id] = entry.next;
      if (entry.changed) result.changed.push(entry.page.id);
    }

    if (result.changed.length > 0) {
      if (state.pendingSince == null) state.pendingSince = nowMs;
      for (const id of result.changed) {
        if (!state.pendingUrls.includes(id)) state.pendingUrls.push(id);
      }
      state.pendingUrls = state.pendingUrls.slice(0, 20);
      log.info?.(`HNBGU sentinel: changed pages ${result.changed.join(", ")}`);
    }

    const decision = evaluateDispatch({ state, latestRun, nowMs });
    if (decision.pendingCovered) {
      state.pendingSince = null;
      state.pendingUrls = [];
      result.pendingCleared = true;
    }
    if (
      latestRun != null
      && state.lastDispatchAttemptAt != null
      && Number(latestRun.started_at) >= state.lastDispatchAttemptAt
    ) {
      state.lastDispatchError = null;
    }

    if (decision.dispatch) {
      state.lastDispatchAttemptAt = nowMs;
      state.lastDispatchKind = decision.kind;
      try {
        await dispatchWorkflow({ env, kv, fetchImpl, nowMs, mode: "production", origin: "worker-sentinel" });
        state.lastDispatchError = null;
        result.dispatched = decision.kind;
        log.info?.(`HNBGU sentinel: dispatched ${decision.kind} production run`);
      } catch (error) {
        const message = clipError(error);
        state.lastDispatchError = message;
        result.dispatchError = message;
        log.error?.(`HNBGU sentinel: dispatch failed: ${message}`);
        const sent = await maybeAlert({
          env,
          fetchImpl,
          state,
          nowMs,
          log,
          text: `CampusOne HNBGU monitor: workflow dispatch failed (${message}). Monitor may be stale.`,
        });
        if (sent) result.alert = true;
      }
    } else if (decision.reason === "cooldown") {
      result.cooldown = true;
    }

    const stale = latestRun == null || Number(latestRun.started_at) <= nowMs - STALE_ALERT_MS;
    const activeFresh = latestRun != null
      && latestRun.status === "RUNNING"
      && Number(latestRun.heartbeat_at) > nowMs - ACTIVE_HEARTBEAT_MS;
    const dispatchIsOld = state.lastDispatchAttemptAt != null
      && nowMs - state.lastDispatchAttemptAt >= STALE_AFTER_DISPATCH_MS;
    if (stale && !activeFresh && dispatchIsOld && !result.dispatched) {
      const minutesSinceStart = latestRun
        ? Math.round((nowMs - Number(latestRun.started_at)) / 60000)
        : null;
      const status = latestRun ? ` (last status ${latestRun.status})` : "";
      const summary = minutesSinceStart == null
        ? "no production run has started"
        : `no production run has started for ${minutesSinceStart} minutes${status}`;
      const minutesSinceDispatch = Math.round((nowMs - state.lastDispatchAttemptAt) / 60000);
      const sent = await maybeAlert({
        env,
        fetchImpl,
        state,
        nowMs,
        log,
        text: `CampusOne HNBGU monitor: ${summary} despite a dispatch ${minutesSinceDispatch} minutes ago.`,
      });
      if (sent) result.alert = true;
    }

    state.lastResult = result;
    await writeState(kv, state);
    return result;
  } catch (error) {
    const message = clipError(error);
    result.ok = false;
    result.error = message;
    log.error?.(`HNBGU sentinel tick failed: ${message}`);
    const sent = await maybeAlert({
      env,
      fetchImpl,
      state,
      nowMs,
      log,
      text: `CampusOne HNBGU sentinel tick failed: ${message}`,
    });
    if (sent) result.alert = true;
    state.lastResult = result;
    try {
      await writeState(kv, state);
    } catch (persistError) {
      log.error?.(`HNBGU sentinel: could not persist state after failure: ${clipError(persistError)}`);
    }
    return result;
  }
}
