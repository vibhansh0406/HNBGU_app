import "jsr:@supabase/functions-js/edge-runtime.d.ts";

const SUPABASE_URL = Deno.env.get("SUPABASE_URL") ?? "";
const LEGACY_SERVICE_KEY = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "";
const SECRET_KEYS_RAW = Deno.env.get("SUPABASE_SECRET_KEYS") ?? "";
const SECRET_KEYS = (() => {
  try { return JSON.parse(SECRET_KEYS_RAW); } catch { return {}; }
})();
const ADMIN_KEY = LEGACY_SERVICE_KEY || SECRET_KEYS.default || "";
const USE_BEARER = Boolean(LEGACY_SERVICE_KEY);
const ALLOWED_ORIGIN = "https://early-access.bracketers.com";
const SESSION_TTL_MS = 12 * 60 * 60 * 1000;
const RATE_WINDOW_MS = 15 * 60 * 1000;
const RATE_LIMIT = 8;

const corsHeaders = {
  "Access-Control-Allow-Origin": ALLOWED_ORIGIN,
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Access-Control-Allow-Headers": "content-type, x-early-access-session, apikey",
  "Access-Control-Max-Age": "86400",
  "Vary": "Origin",
};

function response(payload: unknown, status = 200) {
  return new Response(JSON.stringify(payload), {
    status,
    headers: {
      ...corsHeaders,
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store, max-age=0",
      "X-Content-Type-Options": "nosniff",
    },
  });
}

async function sha256(value: string): Promise<string> {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(value));
  return Array.from(new Uint8Array(digest)).map((byte) => byte.toString(16).padStart(2, "0")).join("");
}

function randomToken(): string {
  const bytes = new Uint8Array(32);
  crypto.getRandomValues(bytes);
  return Array.from(bytes).map((byte) => byte.toString(16).padStart(2, "0")).join("");
}

async function db(path: string, method = "GET", body?: unknown) {
  if (!SUPABASE_URL || !ADMIN_KEY) throw new Error("Backend configuration unavailable");
  const headers: Record<string, string> = {
    "apikey": ADMIN_KEY,
    "Accept-Profile": "public",
    "Content-Profile": "public",
  };
  if (USE_BEARER) headers["Authorization"] = "Bearer " + ADMIN_KEY;
  if (body !== undefined) {
    headers["Content-Type"] = "application/json";
    headers["Prefer"] = "return=representation";
  }
  const result = await fetch(SUPABASE_URL + "/rest/v1/" + path, {
    method,
    headers,
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  const raw = await result.text();
  if (!result.ok) {
    console.error("Database operation failed", method, path.split("?")[0], result.status, raw.slice(0, 300));
    throw new Error("Database operation failed");
  }
  if (!raw) return null;
  try { return JSON.parse(raw); } catch { return null; }
}

function clean(value: unknown, max: number): string {
  return String(value ?? "").trim().slice(0, max);
}

async function rateLimited(req: Request): Promise<boolean> {
  const forwarded = req.headers.get("x-forwarded-for") ?? "";
  const clientIp = forwarded.split(",")[0].trim() || "unknown";
  const ipHash = await sha256(clientIp + "|" + ADMIN_KEY);
  const since = new Date(Date.now() - RATE_WINDOW_MS).toISOString();
  const attempts = await db(
    "ea_access_attempts?ip_hash=eq." + ipHash +
    "&created_at=gte." + encodeURIComponent(since) +
    "&select=id&limit=" + RATE_LIMIT
  );
  return Array.isArray(attempts) && attempts.length >= RATE_LIMIT;
}

async function recordFailedAttempt(req: Request) {
  const forwarded = req.headers.get("x-forwarded-for") ?? "";
  const clientIp = forwarded.split(",")[0].trim() || "unknown";
  const ipHash = await sha256(clientIp + "|" + ADMIN_KEY);
  await db("ea_access_attempts", "POST", { ip_hash: ipHash });
}

async function findSession(req: Request) {
  const rawToken = req.headers.get("x-early-access-session") ?? "";
  if (!/^[a-f0-9]{64}$/.test(rawToken)) return null;
  const tokenHash = await sha256(rawToken);
  const now = encodeURIComponent(new Date().toISOString());
  const sessions = await db(
    "ea_sessions?token_hash=eq." + tokenHash +
    "&revoked_at=is.null&expires_at=gt." + now +
    "&select=id,invite_id,expires_at&limit=1"
  );
  return Array.isArray(sessions) && sessions.length ? sessions[0] : null;
}

Deno.serve(async (req: Request) => {
  const origin = req.headers.get("origin") ?? "";
  if (origin !== ALLOWED_ORIGIN) {
    return new Response("Not found", { status: 404, headers: { "Cache-Control": "no-store" } });
  }

  if (req.method === "OPTIONS") {
    return new Response(null, { status: 204, headers: corsHeaders });
  }
  if (req.method !== "POST") return response({ ok: false, error: "Method not allowed" }, 405);

  try {
    const raw = await req.text();
    if (raw.length > 12000) return response({ ok: false, error: "Request too large" }, 413);
    let body: Record<string, unknown>;
    try { body = JSON.parse(raw); } catch { return response({ ok: false, error: "Invalid request" }, 400); }

    const action = String(body.action ?? "");

    if (action === "redeem") {
      if (await rateLimited(req)) return response({ ok: false, error: "Too many attempts. Try again after 15 minutes." }, 429);

      const code = clean(body.code, 80);
      if (!/^COEA-[A-Za-z0-9_-]{32}$/.test(code)) {
        await recordFailedAttempt(req);
        return response({ ok: false, error: "Invite code not recognised." }, 401);
      }

      const codeHash = await sha256(code);
      const invites = await db(
        "ea_invites?code_hash=eq." + codeHash +
        "&is_active=eq.true&select=id,label,expires_at&limit=1"
      );
      const invite = Array.isArray(invites) && invites.length ? invites[0] : null;
      if (!invite || (invite.expires_at && new Date(invite.expires_at).getTime() <= Date.now())) {
        await recordFailedAttempt(req);
        return response({ ok: false, error: "Invite code not recognised or expired." }, 401);
      }

      const sessionToken = randomToken();
      const expiresAt = new Date(Date.now() + SESSION_TTL_MS).toISOString();
      const sessionHash = await sha256(sessionToken);
      await db("ea_sessions", "POST", {
        invite_id: invite.id,
        token_hash: sessionHash,
        expires_at: expiresAt,
      });
      await db("ea_invites?id=eq." + invite.id, "PATCH", {
        last_used_at: new Date().toISOString(),
      });

      return response({
        ok: true,
        sessionToken,
        expiresAt,
        inviteLabel: invite.label,
      });
    }

    if (action === "status") {
      const session = await findSession(req);
      if (!session) return response({ ok: false, error: "Session expired. Enter your invite code again." }, 401);
      const invites = await db("ea_invites?id=eq." + session.invite_id + "&select=label&limit=1");
      const label = Array.isArray(invites) && invites.length ? invites[0].label : "Early access tester";
      return response({ ok: true, inviteLabel: label, expiresAt: session.expires_at });
    }

    if (action === "submit") {
      const session = await findSession(req);
      if (!session) return response({ ok: false, error: "Session expired. Enter your invite code again." }, 401);

      const rating = Number(body.rating);
      const displayName = clean(body.display_name, 100);
      const testerRole = clean(body.tester_role, 60);
      const deviceModel = clean(body.device_model, 100);
      const androidVersion = clean(body.android_version, 40);
      const appVersion = clean(body.app_version, 40);
      const liked = clean(body.liked, 1500);
      const bugs = clean(body.bugs, 2500);
      const suggestions = clean(body.suggestions, 2500);
      const blockerDetails = clean(body.blocker_details, 1500);
      const blockingIssue = body.blocking_issue === true;

      if (!Number.isInteger(rating) || rating < 1 || rating > 5) {
        return response({ ok: false, error: "Please select a rating." }, 400);
      }
      if (!(liked + bugs + suggestions + blockerDetails).trim()) {
        return response({ ok: false, error: "Please add at least one feedback detail." }, 400);
      }
      if (blockingIssue && !blockerDetails) {
        return response({ ok: false, error: "Please describe the issue blocking you." }, 400);
      }

      await db("ea_submissions", "POST", {
        invite_id: session.invite_id,
        session_id: session.id,
        display_name: displayName,
        tester_role: testerRole,
        device_model: deviceModel,
        android_version: androidVersion,
        app_version: appVersion,
        rating,
        liked,
        bugs,
        suggestions,
        blocking_issue: blockingIssue,
        blocker_details: blockerDetails,
      });
      return response({ ok: true });
    }

    return response({ ok: false, error: "Unknown action." }, 400);
  } catch (error) {
    console.error("Early access request failed", error instanceof Error ? error.message : "unknown error");
    return response({ ok: false, error: "The service is temporarily unavailable. Please try again." }, 500);
  }
});
