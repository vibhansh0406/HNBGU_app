import { serve } from "https://deno.land/std@0.177.0/http/server.ts";
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const supabaseUrl = Deno.env.get("SUPABASE_URL")!;
const supabaseServiceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;

serve(async (req) => {
  // Handle CORS preflight
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: { "Access-Control-Allow-Origin": "*", "Access-Control-Allow-Headers": "authorization, apikey, content-type" } });
  }

  try {
    // Get the authorization header
    const authHeader = req.headers.get("Authorization");
    if (!authHeader) {
      return new Response(JSON.stringify({ ok: false, error: "Missing authorization header" }), {
        status: 401,
        headers: { "Content-Type": "application/json", "Access-Control-Allow-Origin": "*" },
      });
    }

    // Create a Supabase client with the service role key for DB operations
    const supabase = createClient(supabaseUrl, supabaseServiceKey);

    // Verify the user's JWT
    const token = authHeader.replace("Bearer ", "");
    const { data: { user }, error: authError } = await supabase.auth.getUser(token);

    if (authError || !user) {
      return new Response(JSON.stringify({ ok: false, error: "Invalid or expired token" }), {
        status: 401,
        headers: { "Content-Type": "application/json", "Access-Control-Allow-Origin": "*" },
      });
    }

    const userId = user.id;

    // Enforce suspended-account boundary even while an access token has not expired.
    const { data: profileRow } = await supabase
      .from("profiles")
      .select("is_suspended")
      .eq("id", userId)
      .maybeSingle();
    if (profileRow?.is_suspended === true) {
      return new Response(JSON.stringify({ ok: false, error: "Account suspended" }), {
        status: 403,
        headers: { "Content-Type": "application/json", "Access-Control-Allow-Origin": "*" },
      });
    }

    // Bound request body size before parsing JSON (prevents memory abuse).
    const rawBody = await req.text();
    if (rawBody.length > 4096) {
      return new Response(JSON.stringify({ ok: false, error: "Payload too large" }), {
        status: 413,
        headers: { "Content-Type": "application/json", "Access-Control-Allow-Origin": "*" },
      });
    }
    let body: Record<string, unknown> = {};
    try {
      const parsed = JSON.parse(rawBody || "{}");
      if (parsed && typeof parsed === "object" && !Array.isArray(parsed)) body = parsed;
    } catch {
      return new Response(JSON.stringify({ ok: false, error: "Malformed JSON" }), {
        status: 400,
        headers: { "Content-Type": "application/json", "Access-Control-Allow-Origin": "*" },
      });
    }
    const fcm_token = typeof body.fcm_token === "string" ? body.fcm_token.trim() : "";
    const device_platform =
      body.device_platform === "ios" || body.device_platform === "android"
        ? body.device_platform
        : "android";
    const device_name = typeof body.device_name === "string" ? body.device_name.trim().slice(0, 200) : "";

    if (!fcm_token || fcm_token.length > 1024) {
      return new Response(JSON.stringify({ ok: false, error: "Missing or invalid fcm_token" }), {
        status: 400,
        headers: { "Content-Type": "application/json", "Access-Control-Allow-Origin": "*" },
      });
    }

    // One device token must belong to one account. Deactivate any previous
    // user's row for this token before registering the current user, so a
    // shared/resold device stops receiving the old student's pushes.
    const { error: deactivateError } = await supabase
      .from("device_tokens")
      .update({ is_active: false, updated_at: Date.now() })
      .eq("fcm_token", fcm_token)
      .neq("user_id", userId);

    if (deactivateError) {
      console.error("Token deactivation error:", deactivateError);
      return new Response(JSON.stringify({ ok: false, error: "Database error" }), {
        status: 500,
        headers: { "Content-Type": "application/json", "Access-Control-Allow-Origin": "*" },
      });
    }

    // Upsert the device token with the service-role client. user_id comes
    // from the verified getUser() token above, never from the request body.
    // The stored email likewise comes from the verified user, not the client.
    const { error: dbError } = await supabase
      .from("device_tokens")
      .upsert({
        user_id: userId,
        fcm_token: fcm_token,
        device_platform: device_platform,
        device_name: device_name,
        email: (user.email || "").slice(0, 320),
        is_active: true,
        updated_at: Date.now(),
      }, { onConflict: "user_id, fcm_token" });

    if (dbError) {
      console.error("Database error:", dbError);
      return new Response(JSON.stringify({ ok: false, error: "Database error" }), {
        status: 500,
        headers: { "Content-Type": "application/json", "Access-Control-Allow-Origin": "*" },
      });
    }

    return new Response(JSON.stringify({ ok: true, message: "Device token registered" }), {
      status: 200,
      headers: { "Content-Type": "application/json", "Access-Control-Allow-Origin": "*" },
    });
  } catch (error) {
    console.error("Edge function error:", error);
    return new Response(JSON.stringify({ ok: false, error: "Internal server error" }), {
      status: 500,
      headers: { "Content-Type": "application/json", "Access-Control-Allow-Origin": "*" },
    });
  }
});
