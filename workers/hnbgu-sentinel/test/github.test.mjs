import test from "node:test";
import assert from "node:assert/strict";
import { verify } from "node:crypto";
import { createAppJwt, dispatchWorkflow } from "../src/github.js";
import { FakeKV, MINUTE, makeEnv, makeRsaPkcs1Key } from "./helpers.mjs";

const T = 1_800_000_000_000;
const REPO = "vibhansh0406/HNBGU_app";
const DISPATCH_URL = `https://api.github.com/repos/${REPO}/actions/workflows/hnbgu-monitor.yml/dispatches`;

function json(value, status = 200) {
  return new Response(JSON.stringify(value), {
    status,
    headers: { "content-type": "application/json" },
  });
}

test("createAppJwt signs RS256 claims with a PKCS#1 GitHub App key", async () => {
  const { privateKeyPem, publicKeyPem } = makeRsaPkcs1Key();
  const nowSec = 1_798_500_000;
  const token = await createAppJwt({ appId: "12345", privateKeyPem, nowSec });
  const [headerPart, payloadPart, signaturePart] = token.split(".");
  assert.equal(JSON.parse(Buffer.from(headerPart, "base64url").toString("utf8")).alg, "RS256");
  assert.equal(JSON.parse(Buffer.from(headerPart, "base64url").toString("utf8")).typ, "JWT");
  const payload = JSON.parse(Buffer.from(payloadPart, "base64url").toString("utf8"));
  assert.equal(payload.iss, "12345");
  assert.equal(payload.iat, nowSec - 60);
  assert.equal(payload.exp, nowSec + 540);
  assert.equal(
    verify(
      "RSA-SHA256",
      Buffer.from(`${headerPart}.${payloadPart}`),
      publicKeyPem,
      Buffer.from(signaturePart, "base64url"),
    ),
    true,
  );

  const escapedKey = privateKeyPem.replace(/\n/g, "\\n");
  const escapedToken = await createAppJwt({ appId: 12345, privateKeyPem: escapedKey, nowSec });
  assert.equal(escapedToken.split(".").length, 3);
});

test("dispatchWorkflow uses a cached GitHub App installation token and refreshes on 401", async () => {
  const { privateKeyPem } = makeRsaPkcs1Key();
  const env = makeEnv({
    GITHUB_APP_ID: "12345",
    GITHUB_APP_PRIVATE_KEY: privateKeyPem,
    GITHUB_DISPATCH_TOKEN: "",
  });
  const kv = new FakeKV();
  let nowMs = T;
  const tokenSeq = ["inst-token-1", "inst-token-2"];
  const dispatchStatuses = [204, 204, 401, 204];
  const calls = [];
  const dispatchAuths = [];
  let installationCalls = 0;
  let tokenCalls = 0;

  const fetchImpl = async (input, init = {}) => {
    const url = typeof input === "string" ? input : input.url;
    const method = (init.method || "GET").toUpperCase();
    const headers = new Headers(init.headers || {});
    calls.push({ url, method, headers, body: init.body ? JSON.parse(String(init.body)) : null });

    if (method === "GET" && url === `https://api.github.com/repos/${REPO}/installation`) {
      installationCalls += 1;
      assert.match(headers.get("authorization"), /^Bearer [^.]+\.[^.]+\.[^.]+$/);
      assert.equal(headers.get("x-github-api-version"), "2022-11-28");
      return json({ id: 987 });
    }
    if (method === "POST" && url === "https://api.github.com/app/installations/987/access_tokens") {
      tokenCalls += 1;
      return json({
        token: tokenSeq.shift(),
        expires_at: new Date(nowMs + 55 * MINUTE).toISOString(),
      }, 201);
    }
    if (method === "POST" && url === DISPATCH_URL) {
      dispatchAuths.push(headers.get("authorization"));
      const status = dispatchStatuses.shift();
      return new Response(status === 204 ? null : "denied", { status });
    }
    throw new Error(`Unexpected fetch ${method} ${url}`);
  };

  const first = await dispatchWorkflow({ env, kv, fetchImpl, nowMs, mode: "production", origin: "worker-sentinel" });
  assert.deepEqual(first, { accepted: true, status: 204 });
  assert.equal(tokenCalls, 1);
  assert.equal(installationCalls, 1);
  assert.deepEqual(dispatchAuths, ["Bearer inst-token-1"]);

  nowMs = T + 10 * MINUTE;
  await dispatchWorkflow({ env, kv, fetchImpl, nowMs, mode: "production", origin: "worker-sentinel" });
  assert.equal(tokenCalls, 1);
  assert.equal(installationCalls, 1);
  assert.deepEqual(dispatchAuths, ["Bearer inst-token-1", "Bearer inst-token-1"]);

  nowMs = T + 11 * MINUTE;
  await dispatchWorkflow({ env, kv, fetchImpl, nowMs, mode: "production", origin: "worker-sentinel" });
  assert.equal(tokenCalls, 2);
  assert.deepEqual(dispatchAuths, [
    "Bearer inst-token-1",
    "Bearer inst-token-1",
    "Bearer inst-token-1",
    "Bearer inst-token-2",
  ]);

  const dispatchCalls = calls.filter((c) => c.url === DISPATCH_URL);
  assert.equal(dispatchCalls.length, 4);
  for (const call of dispatchCalls) {
    assert.deepEqual(call.body, {
      ref: "main",
      inputs: { mode: "production", origin: "worker-sentinel" },
    });
  }
  assert.ok(kv.puts.some((entry) => entry.key.startsWith("sentinel:github-token") && entry.options?.expirationTtl > 0));
});

test("dispatchWorkflow falls back to a scoped PAT when App credentials are absent", async () => {
  const env = makeEnv({ GITHUB_DISPATCH_TOKEN: "pat-token" });
  const calls = [];
  const fetchImpl = async (input, init = {}) => {
    const url = typeof input === "string" ? input : input.url;
    const headers = new Headers(init.headers || {});
    calls.push({ url, method: (init.method || "GET").toUpperCase(), headers, body: JSON.parse(String(init.body)) });
    return new Response(null, { status: 204 });
  };

  const result = await dispatchWorkflow({
    env,
    kv: new FakeKV(),
    fetchImpl,
    nowMs: T,
    mode: "diagnostic",
    origin: "manual",
  });
  assert.deepEqual(result, { accepted: true, status: 204 });
  assert.equal(calls.length, 1);
  assert.equal(calls[0].url, DISPATCH_URL);
  assert.equal(calls[0].headers.get("authorization"), "Bearer pat-token");
  assert.deepEqual(calls[0].body, { ref: "main", inputs: { mode: "diagnostic", origin: "manual" } });
});

test("dispatchWorkflow reports non-204 failures without leaking credentials", async () => {
  const env = makeEnv({ GITHUB_DISPATCH_TOKEN: "pat-token" });
  const fetchImpl = async () => new Response("Resource not accessible by integration", { status: 403 });
  await assert.rejects(
    dispatchWorkflow({ env, kv: new FakeKV(), fetchImpl, nowMs: T }),
    (error) => {
      assert.match(error.message, /dispatch failed: HTTP 403/);
      assert.equal(error.message.includes("pat-token"), false);
      assert.equal(error.status, 403);
      return true;
    },
  );
});

test("dispatchWorkflow fails clearly when no GitHub credential is configured", async () => {
  const env = makeEnv({ GITHUB_DISPATCH_TOKEN: "" });
  const fetchImpl = async () => {
    throw new Error("network must not be called");
  };
  await assert.rejects(
    dispatchWorkflow({ env, kv: new FakeKV(), fetchImpl, nowMs: T }),
    /GitHub credentials/i,
  );
});
