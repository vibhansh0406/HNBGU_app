import test from "node:test";
import assert from "node:assert/strict";
import {
  WATCH_PAGES,
  STATE_KEY,
  evaluateDispatch,
  runScheduledTick,
} from "../src/sentinel.js";
import { handleFetch } from "../src/index.js";
import {
  DEFAULT_PAGE_BODY,
  DEFAULT_PAGE_ETAG,
  DEFAULT_PAGE_LAST_MODIFIED,
  MINUTE,
  NOW,
  makeEnv,
  makeHarness,
  quietLog,
  runRecord,
} from "./helpers.mjs";

const CIRCULARS = "https://www.hnbgu.ac.in/notification-circulars?page=0";

function tick(h, nowMs = NOW) {
  return runScheduledTick({
    env: h.env,
    kv: h.kv,
    fetchImpl: h.fetch,
    nowMs,
    log: quietLog,
  });
}

async function baseline(h, startedMinutesAgo = 30) {
  h.runs = [runRecord({ startedAt: NOW - startedMinutesAgo * MINUTE })];
  return tick(h, NOW);
}

test("baseline tick stores validators and hashes without dispatching", async () => {
  const h = makeHarness();
  const first = await baseline(h, 30);
  assert.equal(first.ok, true);
  assert.deepEqual(first.changed, []);
  assert.equal(h.dispatchCalls.length, 0);
  assert.equal(h.pageCalls.length, WATCH_PAGES.length);
  assert.ok(h.pageCalls.every((c) => !c.headers.get("if-none-match")));
  assert.ok(h.pageCalls.every((c) => !c.headers.get("if-modified-since")));

  const state = h.kv.json(STATE_KEY);
  assert.equal(state.urls.circulars.etag, DEFAULT_PAGE_ETAG);
  assert.equal(state.urls.circulars.lastModified, DEFAULT_PAGE_LAST_MODIFIED);
  assert.match(state.urls.circulars.hash, /^[0-9a-f]{64}$/);

  h.runs = [runRecord({ startedAt: NOW - 29 * MINUTE })];
  const second = await tick(h, NOW + 5 * MINUTE);
  assert.equal(second.ok, true);
  assert.deepEqual(second.changed, []);
  assert.equal(h.dispatchCalls.length, 0);
  const conditionalCalls = h.pageCalls.slice(WATCH_PAGES.length);
  assert.equal(conditionalCalls.length, WATCH_PAGES.length);
  assert.ok(conditionalCalls.every((c) => c.headers.get("if-none-match") === DEFAULT_PAGE_ETAG));
  assert.ok(conditionalCalls.every((c) => c.headers.get("if-modified-since") === DEFAULT_PAGE_LAST_MODIFIED));
  assert.deepEqual(new Set(h.pageCalls.map((c) => new URL(c.url).hostname)), new Set([
    "www.hnbgu.ac.in",
    "hnbgu.ac.in",
  ]));
});

test("changed page content dispatches one production workflow and marks pending", async () => {
  const h = makeHarness();
  await baseline(h, 30);
  h.pages[CIRCULARS] = {
    body: "<html><body>new circular 407</body></html>",
    etag: '"new-2"',
    lastModified: "Tue, 29 Dec 2026 08:00:00 GMT",
  };

  const changedAt = NOW + 5 * MINUTE;
  const result = await tick(h, changedAt);
  assert.equal(result.ok, true);
  assert.deepEqual(result.changed, ["circulars"]);
  assert.equal(result.dispatched, "change");
  assert.equal(h.dispatchCalls.length, 1);
  const dispatch = h.dispatchCalls[0];
  assert.equal(
    dispatch.url,
    "https://api.github.com/repos/vibhansh0406/HNBGU_app/actions/workflows/hnbgu-monitor.yml/dispatches",
  );
  assert.equal(dispatch.headers.get("authorization"), "Bearer pat-token");
  assert.deepEqual(dispatch.body, {
    ref: "main",
    inputs: { mode: "production", origin: "worker-sentinel" },
  });

  const state = h.kv.json(STATE_KEY);
  assert.equal(state.pendingSince, changedAt);
  assert.deepEqual(state.pendingUrls, ["circulars"]);
  assert.equal(state.lastDispatchAttemptAt, changedAt);
  assert.equal(state.lastDispatchKind, "change");

  const circularsCalls = h.pageCalls.filter((c) => c.url === CIRCULARS);
  assert.equal(circularsCalls.at(-1).headers.get("if-none-match"), DEFAULT_PAGE_ETAG);
});

test("ETag churn with identical body does not trigger a dispatch", async () => {
  const h = makeHarness();
  await baseline(h, 30);
  h.pages[CIRCULARS] = {
    body: DEFAULT_PAGE_BODY,
    etag: '"new-2"',
    lastModified: "Tue, 29 Dec 2026 08:00:00 GMT",
  };

  const result = await tick(h, NOW + 5 * MINUTE);
  assert.equal(result.ok, true);
  assert.deepEqual(result.changed, []);
  assert.equal(h.dispatchCalls.length, 0);
  const state = h.kv.json(STATE_KEY);
  assert.equal(state.urls.circulars.etag, '"new-2"');
  assert.equal(state.pendingSince, null);
});

test("pending change is cleared after a successful run that started after detection", async () => {
  const h = makeHarness();
  await baseline(h, 30);
  h.pages[CIRCULARS] = { body: "<html>changed</html>", etag: '"new-2"' };
  const changedAt = NOW + 5 * MINUTE;
  await tick(h, changedAt);
  assert.equal(h.dispatchCalls.length, 1);

  const cooldownTick = await tick(h, changedAt + 5 * MINUTE);
  assert.equal(cooldownTick.cooldown, true);
  assert.equal(h.dispatchCalls.length, 1);
  assert.equal(h.kv.json(STATE_KEY).pendingSince, changedAt);

  h.runs = [runRecord({
    status: "SUCCESS",
    startedAt: changedAt + MINUTE,
    heartbeatAt: changedAt + 2 * MINUTE,
  })];
  const coveredTick = await tick(h, changedAt + 21 * MINUTE);
  assert.equal(coveredTick.pendingCleared, true);
  assert.equal(coveredTick.dispatched, null);
  assert.equal(h.dispatchCalls.length, 1);
  const state = h.kv.json(STATE_KEY);
  assert.equal(state.pendingSince, null);
  assert.deepEqual(state.pendingUrls, []);
});

test("failed production run does not clear a pending change and retries it", async () => {
  const h = makeHarness();
  await baseline(h, 30);
  h.pages[CIRCULARS] = { body: "<html>changed</html>", etag: '"new-2"' };
  const changedAt = NOW + 5 * MINUTE;
  await tick(h, changedAt);
  assert.equal(h.dispatchCalls.length, 1);

  h.runs = [runRecord({
    status: "FAILED",
    startedAt: changedAt + MINUTE,
    heartbeatAt: changedAt + 90 * 1000,
  })];
  const retry = await tick(h, changedAt + 25 * MINUTE);
  assert.equal(retry.dispatched, "change");
  assert.equal(h.dispatchCalls.length, 2);
  assert.equal(h.kv.json(STATE_KEY).pendingSince, changedAt);

  h.runs = [runRecord({
    status: "PARTIAL",
    startedAt: changedAt + 26 * MINUTE,
    heartbeatAt: changedAt + 27 * MINUTE,
  })];
  const afterPartial = await tick(h, changedAt + 50 * MINUTE);
  assert.equal(afterPartial.pendingCleared, false);
  assert.equal(afterPartial.dispatched, "change");
  assert.equal(h.dispatchCalls.length, 3);
  assert.equal(h.kv.json(STATE_KEY).pendingSince, changedAt);
});

test("evaluateDispatch enforces cadence, active heartbeat, cooldown and pending coverage", () => {
  const T = 1_800_000_000_000;
  const at = (status, startedMin, heartbeatMin) => ({
    status,
    started_at: T - startedMin * MINUTE,
    heartbeat_at: T - heartbeatMin * MINUTE,
  });
  const base = { pendingSince: null, pendingUrls: [], lastDispatchAttemptAt: null };

  assert.equal(evaluateDispatch({ state: base, latestRun: null, nowMs: T }).kind, "heartbeat");

  const recent = evaluateDispatch({ state: base, latestRun: at("SUCCESS", 19, 17), nowMs: T });
  assert.equal(recent.dispatch, false);
  assert.equal(recent.reason, "recent_run");

  const fresh = evaluateDispatch({ state: base, latestRun: at("SUCCESS", 20, 18), nowMs: T });
  assert.equal(fresh.dispatch, false);
  assert.equal(fresh.reason, "fresh");

  const heartbeat = evaluateDispatch({ state: base, latestRun: at("SUCCESS", 90, 88), nowMs: T });
  assert.equal(heartbeat.kind, "heartbeat");

  const active = evaluateDispatch({ state: base, latestRun: at("RUNNING", 120, 5), nowMs: T });
  assert.equal(active.dispatch, false);
  assert.equal(active.reason, "active_run");

  const staleRunner = evaluateDispatch({ state: base, latestRun: at("RUNNING", 120, 91), nowMs: T });
  assert.equal(staleRunner.kind, "heartbeat");

  const pending = { pendingSince: T - 5 * MINUTE, pendingUrls: ["circulars"], lastDispatchAttemptAt: null };
  const change = evaluateDispatch({ state: pending, latestRun: at("SUCCESS", 25, 23), nowMs: T });
  assert.equal(change.kind, "change");
  assert.equal(change.pendingCovered, false);

  const pendingRecent = evaluateDispatch({ state: pending, latestRun: at("SUCCESS", 10, 8), nowMs: T });
  assert.equal(pendingRecent.dispatch, false);
  assert.equal(pendingRecent.reason, "recent_run");

  const covered = { pendingSince: T - 30 * MINUTE, pendingUrls: ["circulars"], lastDispatchAttemptAt: null };
  const coveredResult = evaluateDispatch({ state: covered, latestRun: at("SUCCESS", 10, 8), nowMs: T });
  assert.equal(coveredResult.pendingCovered, true);
  assert.equal(coveredResult.dispatch, false);

  const failedCover = evaluateDispatch({ state: covered, latestRun: at("FAILED", 25, 24), nowMs: T });
  assert.equal(failedCover.pendingCovered, false);
  assert.equal(failedCover.kind, "change");

  const cooldownState = {
    pendingSince: T - 35 * MINUTE,
    pendingUrls: ["circulars"],
    lastDispatchAttemptAt: T - 10 * MINUTE,
  };
  const cooling = evaluateDispatch({ state: cooldownState, latestRun: at("SUCCESS", 40, 38), nowMs: T });
  assert.equal(cooling.dispatch, false);
  assert.equal(cooling.reason, "cooldown");

  const cooled = evaluateDispatch({
    state: { ...cooldownState, lastDispatchAttemptAt: T - 20 * MINUTE },
    latestRun: at("SUCCESS", 40, 38),
    nowMs: T,
  });
  assert.equal(cooled.kind, "change");
});

test("paused monitor skips page checks and dispatch, and preserves pending work", async () => {
  const pausedH = makeHarness();
  pausedH.paused = true;
  pausedH.runs = [runRecord({ startedAt: NOW - 30 * MINUTE })];
  const pausedResult = await tick(pausedH, NOW);
  assert.equal(pausedResult.ok, true);
  assert.equal(pausedResult.skipped, "paused");
  assert.equal(pausedH.pageCalls.length, 0);
  assert.equal(pausedH.dispatchCalls.length, 0);
  assert.equal(pausedH.alertCalls.length, 0);

  const h = makeHarness();
  await baseline(h, 30);
  h.pages[CIRCULARS] = { body: "<html>changed</html>", etag: '"new-2"' };
  const changedAt = NOW + 5 * MINUTE;
  await tick(h, changedAt);
  const pagesBeforePause = h.pageCalls.length;

  h.paused = true;
  const duringPause = await tick(h, changedAt + 25 * MINUTE);
  assert.equal(duringPause.skipped, "paused");
  assert.equal(h.pageCalls.length, pagesBeforePause);
  assert.equal(h.dispatchCalls.length, 1);
  assert.equal(h.kv.json(STATE_KEY).pendingSince, changedAt);

  h.paused = false;
  const resumed = await tick(h, changedAt + 26 * MINUTE);
  assert.equal(resumed.dispatched, "change");
  assert.equal(h.dispatchCalls.length, 2);
});

test("supabase failure fails closed and alerts the owner with a cooldown", async () => {
  const h = makeHarness();
  h.runs = [runRecord({ startedAt: NOW - 30 * MINUTE })];
  h.supabaseFail = true;

  const first = await tick(h, NOW);
  assert.equal(first.ok, false);
  assert.match(first.error, /503/);
  assert.equal(h.pageCalls.length, 0);
  assert.equal(h.dispatchCalls.length, 0);
  assert.equal(h.alertCalls.length, 1);
  assert.equal(h.alertCalls[0].body.chat_id, "7374511203");
  assert.match(h.alertCalls[0].body.text, /sentinel tick failed/i);
  assert.ok(h.alertCalls[0].url.endsWith("/bottelegram-token/sendMessage"));

  const second = await tick(h, NOW + 5 * MINUTE);
  assert.equal(second.ok, false);
  assert.equal(h.alertCalls.length, 1);

  const third = await tick(h, NOW + 61 * MINUTE);
  assert.equal(third.ok, false);
  assert.equal(h.alertCalls.length, 2);
});

test("dispatch failure keeps pending work, alerts, and retries after cooldown", async () => {
  const h = makeHarness();
  await baseline(h, 30);
  h.pages[CIRCULARS] = { body: "<html>changed</html>", etag: '"new-2"' };
  h.dispatchStatuses = [500];
  const changedAt = NOW + 5 * MINUTE;

  const failed = await tick(h, changedAt);
  assert.equal(h.dispatchCalls.length, 1);
  assert.match(failed.dispatchError, /500/);
  assert.equal(h.alertCalls.length, 1);
  assert.match(h.alertCalls[0].body.text, /dispatch failed/i);
  let state = h.kv.json(STATE_KEY);
  assert.equal(state.pendingSince, changedAt);
  assert.match(state.lastDispatchError, /500/);
  assert.equal(state.lastDispatchAttemptAt, changedAt);

  const cooling = await tick(h, changedAt + 5 * MINUTE);
  assert.equal(cooling.cooldown, true);
  assert.equal(h.dispatchCalls.length, 1);
  assert.equal(h.alertCalls.length, 1);

  const retried = await tick(h, changedAt + 20 * MINUTE);
  assert.equal(h.dispatchCalls.length, 2);
  assert.equal(retried.dispatched, "change");
  state = h.kv.json(STATE_KEY);
  assert.equal(state.lastDispatchError, null);
  assert.equal(state.lastDispatchAttemptAt, changedAt + 20 * MINUTE);
  assert.equal(state.pendingSince, changedAt);
});

test("heartbeat dispatches production when no run started for 90 minutes", async () => {
  const h = makeHarness();
  const first = await baseline(h, 89);
  assert.equal(first.ok, true);
  assert.equal(h.dispatchCalls.length, 0);

  const second = await tick(h, NOW + 2 * MINUTE);
  assert.equal(second.dispatched, "heartbeat");
  assert.equal(h.dispatchCalls.length, 1);
  assert.deepEqual(h.dispatchCalls[0].body, {
    ref: "main",
    inputs: { mode: "production", origin: "worker-sentinel" },
  });
  assert.equal(h.kv.json(STATE_KEY).lastDispatchKind, "heartbeat");
});

test("a page fetch failure is tolerated and keeps the previous page state", async () => {
  const h = makeHarness();
  await baseline(h, 30);
  h.pages[CIRCULARS] = { error: "connection reset" };
  h.runs = [runRecord({ startedAt: NOW - 29 * MINUTE })];

  const result = await tick(h, NOW + 5 * MINUTE);
  assert.equal(result.ok, true);
  assert.equal(result.pageFailures, 1);
  assert.equal(result.dispatched, null);
  assert.equal(h.dispatchCalls.length, 0);
  assert.equal(h.kv.json(STATE_KEY).urls.circulars.etag, DEFAULT_PAGE_ETAG);
});

test("stale monitor alerts when an accepted dispatch still has no started run", async () => {
  const h = makeHarness();
  await baseline(h, 30);
  h.runs = [runRecord({
    status: "SUCCESS",
    startedAt: NOW - 3 * 60 * MINUTE,
    heartbeatAt: NOW - 3 * 60 * MINUTE + 5 * MINUTE,
  })];

  const dispatchedAt = NOW + 5 * MINUTE;
  const accepted = await tick(h, dispatchedAt);
  assert.equal(accepted.dispatched, "heartbeat");
  assert.equal(h.alertCalls.length, 0);
  const dispatchesAfterAccept = h.dispatchCalls.length;

  const waiting = await tick(h, dispatchedAt + 5 * MINUTE);
  assert.equal(waiting.cooldown, true);
  assert.equal(h.alertCalls.length, 0);

  const stale = await tick(h, dispatchedAt + 16 * MINUTE);
  assert.equal(stale.ok, true);
  assert.equal(h.dispatchCalls.length, dispatchesAfterAccept);
  assert.equal(h.alertCalls.length, 1);
  assert.match(h.alertCalls[0].body.text, /no production run/i);

  const cooldown = await tick(h, dispatchedAt + 21 * MINUTE);
  assert.equal(cooldown.ok, true);
  assert.equal(h.alertCalls.length, 1);
  assert.equal(h.dispatchCalls.length, dispatchesAfterAccept + 1);
});

test("diagnostic endpoint stays inert unless the admin key matches", async () => {
  const env = makeEnv({ SENTINEL_DIAG_KEY: "diag-secret" });
  const h = makeHarness({ env });
  env.SENTINEL_STATE = h.kv;
  const options = { fetchImpl: h.fetch, nowMs: NOW };

  const root = await handleFetch(new Request("https://sentinel.example/"), env, options);
  assert.equal(root.status, 404);
  assert.equal(await root.text(), "Not found");

  const noKey = await handleFetch(
    new Request("https://sentinel.example/diag", { method: "POST" }),
    env,
    options,
  );
  assert.equal(noKey.status, 404);

  const wrongKey = await handleFetch(
    new Request("https://sentinel.example/diag", { method: "POST", headers: { "x-sentinel-key": "wrong" } }),
    env,
    options,
  );
  assert.equal(wrongKey.status, 404);
  assert.equal(h.dispatchCalls.length, 0);

  const ok = await handleFetch(
    new Request("https://sentinel.example/diag", { method: "POST", headers: { "x-sentinel-key": "diag-secret" } }),
    env,
    options,
  );
  assert.equal(ok.status, 200);
  assert.deepEqual(await ok.json(), { accepted: true, status: 204 });
  assert.equal(h.dispatchCalls.length, 1);
  assert.deepEqual(h.dispatchCalls[0].body, {
    ref: "main",
    inputs: { mode: "diagnostic", origin: "manual" },
  });

  const noSecretEnv = makeEnv({ SENTINEL_DIAG_KEY: "" });
  const disabled = await handleFetch(
    new Request("https://sentinel.example/diag", { method: "POST", headers: { "x-sentinel-key": "diag-secret" } }),
    noSecretEnv,
    options,
  );
  assert.equal(disabled.status, 404);
});
