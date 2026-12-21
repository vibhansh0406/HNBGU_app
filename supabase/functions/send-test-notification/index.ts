import { serve } from "https://deno.land/std@0.177.0/http/server.ts";
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const SUPABASE_URL = Deno.env.get("SUPABASE_URL") ?? "";
const SUPABASE_SERVICE_ROLE_KEY = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "";
const FCM_PROJECT_ID = Deno.env.get("FCM_PROJECT_ID") || "campusone-67aba";
const FCM_SERVICE_ACCOUNT_EMAIL = Deno.env.get("FCM_SERVICE_ACCOUNT_EMAIL") ?? "";
const FCM_PRIVATE_KEY = Deno.env.get("FCM_PRIVATE_KEY") ?? "";

// Fixed to the single owner account that requested this diagnostic tool.
// The request body never selects a recipient or supplies a device token.
const OWNER_USER_ID = "b2b52ade-0fcc-4e1d-9c39-ca284789c960";
const TEST_COUNT = 4;
const INTERVAL_MS = 15_000;
const COOLDOWN_MS = 5 * 60_000;

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Content-Type": "application/json",
};

function json(body: Record<string, unknown>, status = 200, extraHeaders: Record<string, string> = {}) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { ...corsHeaders, ...extraHeaders },
  });
}

function base64Url(bytes: Uint8Array): string {
  let binary = "";
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary).replace(/=/g, "").replace(/\+/g, "-").replace(/\//g, "_");
}

function base64UrlText(value: string): string {
  return base64Url(new TextEncoder().encode(value));
}

async function getFcmAccessToken(): Promise<string> {
  if (!SUPABASE_URL || !SUPABASE_SERVICE_ROLE_KEY) {
    throw new Error("Supabase server configuration is incomplete");
  }
  if (!FCM_PROJECT_ID || !FCM_SERVICE_ACCOUNT_EMAIL || !FCM_PRIVATE_KEY) {
    throw new Error("FCM server credentials are not configured");
  }

  const normalizedKey = FCM_PRIVATE_KEY.trim()
    .replace(/^["']|["']$/g, "")
    .replace(/\\r\\n/g, "\n")
    .replace(/\\n/g, "\n")
    .replace(/\\r/g, "\n");
  const keyData = normalizedKey
    .replace(/-----BEGIN [^-]+-----/g, "")
    .replace(/-----END [^-]+-----/g, "")
    .replace(/\s/g, "");

  let keyBytes: Uint8Array;
  try {
    keyBytes = Uint8Array.from(atob(keyData), (character) => character.charCodeAt(0));
  } catch {
    throw new Error("FCM private key could not be decoded");
  }
  if (keyBytes.length === 0) throw new Error("FCM private key is empty");

  const keyBuffer = new ArrayBuffer(keyBytes.byteLength);
  new Uint8Array(keyBuffer).set(keyBytes);
  const cryptoKey = await crypto.subtle.importKey(
    "pkcs8",
    keyBuffer,
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["sign"],
  );

  const nowSeconds = Math.floor(Date.now() / 1000);
  const header = base64UrlText(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const payload = base64UrlText(JSON.stringify({
    iss: FCM_SERVICE_ACCOUNT_EMAIL,
    sub: FCM_SERVICE_ACCOUNT_EMAIL,
    aud: "https://oauth2.googleapis.com/token",
    iat: nowSeconds,
    exp: nowSeconds + 3600,
    scope: "https://www.googleapis.com/auth/firebase.messaging",
  }));
  const signingInput = header + "." + payload;
  const signature = await crypto.subtle.sign(
    "RSASSA-PKCS1-v1_5",
    cryptoKey,
    new TextEncoder().encode(signingInput),
  );
  const assertion = signingInput + "." + base64Url(new Uint8Array(signature));

  const tokenResponse = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion,
    }),
  });
  const tokenPayload = await tokenResponse.json().catch(() => ({}));
  if (!tokenResponse.ok || typeof tokenPayload.access_token !== "string") {
    const reason = typeof tokenPayload.error === "string" ? tokenPayload.error : "HTTP_" + tokenResponse.status;
    throw new Error("Google OAuth token exchange failed: " + reason);
  }
  return tokenPayload.access_token as string;
}

type SendResult = {
  sequence: number;
  accepted: boolean;
  message_id?: string;
  error?: string;
};

async function sendOne(
  accessToken: string,
  registrationToken: string,
  sequence: number,
  runBucket: number,
): Promise<SendResult> {
  const title = "CampusOne Push Test (" + sequence + "/" + TEST_COUNT + ")";
  const body = "Temporary test notification. No campus-wide message has been sent.";
  const response = await fetch(
    "https://fcm.googleapis.com/v1/projects/" + FCM_PROJECT_ID + "/messages:send",
    {
      method: "POST",
      headers: {
        Authorization: "Bearer " + accessToken,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        message: {
          token: registrationToken,
          notification: { title, body },
          data: {
            title,
            body,
            category: "admin_alert",
            target_type: "PUSH_TEST",
            target_id: "campusone-push-test-" + sequence,
            test_run: String(runBucket),
            test_sequence: String(sequence),
          },
          android: {
            priority: "HIGH",
            notification: {
              channel_id: "campusone_admin_alerts_v2",
              sound: "default",
              tag: "campusone-push-test-" + runBucket + "-" + sequence,
            },
          },
        },
      }),
    },
  );

  const payload = await response.json().catch(() => ({}));
  if (!response.ok) {
    const reason = typeof payload?.error?.status === "string"
      ? payload.error.status
      : "HTTP_" + response.status;
    return { sequence, accepted: false, error: reason };
  }
  return {
    sequence,
    accepted: true,
    ...(typeof payload.name === "string" ? { message_id: payload.name } : {}),
  };
}

function sleep(milliseconds: number) {
  return new Promise((resolve) => setTimeout(resolve, milliseconds));
}

serve(async (request: Request) => {
  if (request.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (request.method !== "POST") return json({ ok: false, error: "Method not allowed" }, 405);

  const authorization = request.headers.get("Authorization") ?? "";
  const bearer = authorization.match(/^Bearer\s+(.+)$/i)?.[1];
  if (!bearer) return json({ ok: false, error: "A signed-in Super Admin session is required" }, 401);

  if (!SUPABASE_URL || !SUPABASE_SERVICE_ROLE_KEY) {
    return json({ ok: false, error: "Supabase server configuration is incomplete" }, 500);
  }

  const supabase = createClient(SUPABASE_URL, SUPABASE_SERVICE_ROLE_KEY, {
    auth: { persistSession: false, autoRefreshToken: false },
  });

  const authResult = await supabase.auth.getUser(bearer);
  const user = authResult.data?.user;
  if (authResult.error || !user) return json({ ok: false, error: "The session is invalid or expired" }, 401);

  if (user.id !== OWNER_USER_ID) {
    return json({ ok: false, error: "This test tool is restricted to the configured platform owner" }, 403);
  }

  const { data: profile, error: profileError } = await supabase
    .from("profiles")
    .select("id, role, is_suspended")
    .eq("id", OWNER_USER_ID)
    .maybeSingle();

  if (profileError) {
    console.error("Push test profile lookup failed:", profileError.message);
    return json({ ok: false, error: "Could not verify the owner profile" }, 500);
  }
  if (!profile || profile.role !== "SUPER_ADMIN" || profile.is_suspended === true) {
    return json({ ok: false, error: "Active Super Admin access is required" }, 403);
  }

  const requestBody = await request.json().catch(() => null);
  if (!requestBody || typeof requestBody !== "object" || Array.isArray(requestBody) ||
      Object.keys(requestBody).length !== 0) {
    return json({ ok: false, error: "This endpoint accepts an empty request body only" }, 400);
  }

  const { data: device, error: deviceError } = await supabase
    .from("device_tokens")
    .select("id, fcm_token, device_name")
    .eq("user_id", OWNER_USER_ID)
    .eq("device_platform", "android")
    .eq("is_active", true)
    .order("updated_at", { ascending: false })
    .limit(1)
    .maybeSingle();

  if (deviceError) {
    console.error("Push test device lookup failed:", deviceError.message);
    return json({ ok: false, error: "Could not look up this account's active Android device" }, 500);
  }
  if (!device || typeof device.fcm_token !== "string" || !device.fcm_token.trim()) {
    return json({ ok: false, error: "No active Android notification token is registered for this account" }, 404);
  }

  let fcmAccessToken: string;
  try {
    fcmAccessToken = await getFcmAccessToken();
  } catch (error) {
    const message = error instanceof Error ? error.message : "FCM setup failed";
    console.error("Push test FCM setup failed:", message);
    return json({ ok: false, error: message }, 503);
  }

  const now = Date.now();
  const windowBucket = Math.floor(now / COOLDOWN_MS);
  const cooldownCutoff = now - COOLDOWN_MS;
  const runRecord = {
    window_bucket: windowBucket,
    started_at: now,
    completed_at: null,
    device_name: typeof device.device_name === "string" ? device.device_name : "",
    status: "RUNNING",
    accepted_count: 0,
    failed_count: 0,
  };

  // Atomic compare-and-update makes the cooldown a true five-minute interval,
  // rather than a wall-clock bucket that could be bypassed at a bucket edge.
  const { data: updatedClaim, error: updateClaimError } = await supabase
    .from("campusone_push_test_runs")
    .update(runRecord)
    .eq("user_id", OWNER_USER_ID)
    .lt("started_at", cooldownCutoff)
    .select("user_id");

  if (updateClaimError) {
    console.error("Push test cooldown update failed:", updateClaimError.message);
    return json({ ok: false, error: "Could not reserve a safe test run" }, 500);
  }

  let claimed = Array.isArray(updatedClaim) && updatedClaim.length > 0;
  if (!claimed) {
    const { error: insertClaimError } = await supabase
      .from("campusone_push_test_runs")
      .insert({
        user_id: OWNER_USER_ID,
        ...runRecord,
      });

    if (!insertClaimError) {
      claimed = true;
    } else if (insertClaimError.code !== "23505") {
      console.error("Push test cooldown insert failed:", insertClaimError.message);
      return json({ ok: false, error: "Could not reserve a safe test run" }, 500);
    }
  }

  if (!claimed) {
    const { data: previousRun } = await supabase
      .from("campusone_push_test_runs")
      .select("started_at")
      .eq("user_id", OWNER_USER_ID)
      .maybeSingle();
    const previousStart = Number(previousRun?.started_at ?? now);
    const retryAfter = Math.max(1, Math.ceil((previousStart + COOLDOWN_MS - Date.now()) / 1000));
    return json(
      { ok: false, error: "A test run was already started recently", retry_after_seconds: retryAfter },
      429,
      { "Retry-After": String(retryAfter) },
    );
  }

  const results: SendResult[] = [];
  for (let sequence = 1; sequence <= TEST_COUNT; sequence += 1) {
    if (sequence > 1) await sleep(INTERVAL_MS);
    try {
      results.push(await sendOne(fcmAccessToken, device.fcm_token, sequence, windowBucket));
    } catch {
      results.push({ sequence, accepted: false, error: "NETWORK_ERROR" });
    }
  }

  const accepted = results.filter((result) => result.accepted).length;
  const failed = results.length - accepted;
  const status = accepted === TEST_COUNT ? "SUCCESS" : accepted > 0 ? "PARTIAL" : "FAILED";
  const { error: updateError } = await supabase
    .from("campusone_push_test_runs")
    .update({
      completed_at: Date.now(),
      status,
      accepted_count: accepted,
      failed_count: failed,
    })
    .eq("user_id", OWNER_USER_ID);

  if (updateError) console.error("Push test run audit update failed:", updateError.message);

  return json({
    ok: failed === 0,
    device_name: typeof device.device_name === "string" ? device.device_name : "Android device",
    accepted,
    failed,
    total: TEST_COUNT,
    retry_after_seconds: Math.ceil((COOLDOWN_MS - (Date.now() % COOLDOWN_MS)) / 1000),
    results,
  });
});
