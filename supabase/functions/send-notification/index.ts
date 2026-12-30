import { serve } from "https://deno.land/std@0.177.0/http/server.ts";
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const supabaseUrl = Deno.env.get("SUPABASE_URL")!;
const supabaseServiceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;

// FCM configuration - these must be set as Edge Function secrets
// Keep this aligned with CampusOne/app/google-services.json. An explicit secret can override it per environment.
const FCM_PROJECT_ID = Deno.env.get("FCM_PROJECT_ID") || "campusone-67aba";
const FCM_SERVICE_ACCOUNT_EMAIL = Deno.env.get("FCM_SERVICE_ACCOUNT_EMAIL")!;
const FCM_PRIVATE_KEY = Deno.env.get("FCM_PRIVATE_KEY") ?? ""; // PEM format private key

// Cache the OAuth2 access token
let accessToken: string | null = null;
let tokenExpiry = 0;

function base64Url(value: string): string {
  const bytes = new TextEncoder().encode(value);
  let binary = "";
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary).replace(/=/g, "").replace(/\+/g, "-").replace(/\//g, "_");
}

async function getFcmAccessToken(): Promise<string> {
  if (!FCM_PROJECT_ID || !FCM_SERVICE_ACCOUNT_EMAIL || !FCM_PRIVATE_KEY) {
    throw new Error("FCM server credentials are not configured");
  }
  const now = Date.now();
  if (accessToken && now < tokenExpiry - 60000) {
    return accessToken!;
  }

  // Generate JWT for Google OAuth2
  const header = { alg: "RS256", typ: "JWT" };
  const nowSec = Math.floor(now / 1000);
  const payload = {
    iss: FCM_SERVICE_ACCOUNT_EMAIL,
    sub: FCM_SERVICE_ACCOUNT_EMAIL,
    aud: "https://oauth2.googleapis.com/token",
    iat: nowSec,
    exp: nowSec + 3600,
    scope: "https://www.googleapis.com/auth/firebase.messaging",
  };

  const encoder = new TextEncoder();
  const headerB64 = base64Url(JSON.stringify(header));
  const payloadB64 = base64Url(JSON.stringify(payload));
  const signingInput = `${headerB64}.${payloadB64}`;

  // Sign with the private key (PKCS#8 PKCS#8 PEM)
  // Accept PEM values pasted with real newlines, escaped newlines, or
  // JSON-style surrounding quotes. Strip PEM boundaries and whitespace
  // before base64 decoding; never log the private key itself.
  const normalizedPrivateKey = FCM_PRIVATE_KEY.trim()
    .replace(/^["']|["']$/g, "")
    .replace(/\\r\\n/g, "\n")
    .replace(/\\n/g, "\n")
    .replace(/\\r/g, "\n");
  const keyData = normalizedPrivateKey
    .replace(/-----BEGIN [^-]+-----/g, "")
    .replace(/-----END [^-]+-----/g, "")
    .replace(/\s/g, "");
  if (!keyData || !/^[A-Za-z0-9+/]+={0,2}$/.test(keyData)) {
    throw new Error("FCM_PRIVATE_KEY is not valid PEM/base64; re-save the Google service-account private_key secret");
  }
  let keyBytes: Uint8Array;
  try {
    keyBytes = Uint8Array.from(atob(keyData), (c) => c.charCodeAt(0));
  } catch {
    throw new Error("FCM_PRIVATE_KEY base64 decoding failed; re-save the unquoted PEM private_key from Firebase service account JSON");
  }

  // Copy into a definite ArrayBuffer; Deno 2's DOM types distinguish
  // ArrayBuffer from the broader ArrayBufferLike typed-array backing store.
  const keyBuffer = new ArrayBuffer(keyBytes.byteLength);
  new Uint8Array(keyBuffer).set(keyBytes);
  const cryptoKey = await crypto.subtle.importKey(
    "pkcs8",
    keyBuffer,
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["sign"]
  );

  const signature = await crypto.subtle.sign("RSASSA-PKCS1-v1_5", cryptoKey, encoder.encode(signingInput));
  const signatureBytes = new Uint8Array(signature);
  let signatureBinary = "";
  for (const byte of signatureBytes) signatureBinary += String.fromCharCode(byte);
  const signatureB64 = btoa(signatureBinary).replace(/=/g, "").replace(/\+/g, "-").replace(/\//g, "_");

  const jwt = `${signingInput}.${signatureB64}`;

  // Exchange JWT for access token
  const tokenResponse = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion: jwt,
    }),
  });

  const tokenData = await tokenResponse.json();
  if (!tokenResponse.ok || !tokenData.access_token) {
    throw new Error("Google OAuth token exchange failed: " + (tokenData.error ?? tokenResponse.status));
  }
  accessToken = tokenData.access_token;
  tokenExpiry = now + (tokenData.expires_in || 3600) * 1000;

  return accessToken!;
}

function decodeVerifiedJwtPayload(token: string): Record<string, unknown> {
  const segment = token.split(".")[1];
  if (!segment) return {};
  try {
    let encoded = segment.replace(/-/g, "+").replace(/_/g, "/");
    encoded += "=".repeat((4 - encoded.length % 4) % 4);
    const value = JSON.parse(atob(encoded));
    return value && typeof value === "object" && !Array.isArray(value) ? value : {};
  } catch {
    return {};
  }
}

async function fetchAllRows<T>(
  queryForRange: (from: number, to: number) => any
): Promise<T[]> {
  const rows: T[] = [];
  for (let from = 0; ; from += 1000) {
    const { data, error } = await queryForRange(from, from + 999);
    if (error) throw new Error(`Paginated recipient query failed: ${error.message}`);
    const page = (data ?? []) as T[];
    rows.push(...page);
    if (rows.length > 20000) {
      throw new Error("Notification audience exceeds the 20,000-recipient safety limit");
    }
    if (page.length < 1000) break;
  }
  return rows;
}

async function fetchStudentIds(
  queryForRange: (from: number, to: number) => any
): Promise<string[]> {
  const rows = await fetchAllRows<{ id: string }>(queryForRange);
  return [...new Set(rows.map((row) => row.id).filter(Boolean))];
}

async function sendFcmMessage(
  accessToken: string,
  fcmToken: string,
  title: string,
  body: string,
  data: Record<string, string>
): Promise<{ delivered: boolean; unregistered: boolean }> {
  try {
    const category = data.category || "notice";
    const channelId = category === "announcement"
      ? "campusone_announcements_v2"
      : category === "exam"
        ? "campusone_exams_v2"
        : category === "assignment"
          ? "campusone_assignments_v2"
          : category === "study_material"
            ? "campusone_study_material_v2"
            : category === "admin_alert"
              ? "campusone_admin_alerts_v2"
              : "campusone_notices_v2";

    // Linked notices must reach the Android read check even in the background.
    const linked = Boolean(data.recipient_uid);
    const message = {
      message: {
        token: fcmToken,
        ...(linked ? {} : { notification: { title, body } }),
        data,
        android: {
          priority: "HIGH",
          ...(linked ? {} : {
            notification: {
              channel_id: channelId,
              sound: "default",
              ...(data.dedupe_key ? { tag: data.dedupe_key } : {}),
            },
          }),
          ...(data.dedupe_key ? { collapse_key: data.dedupe_key } : {}),
        },
        apns: {
          payload: {
            aps: {
              sound: "default",
            },
          },
        },
      },
    };

    const maxAttempts = 3;
    for (let attempt = 0; attempt < maxAttempts; attempt++) {
      const response = await fetch(
        `https://fcm.googleapis.com/v1/projects/${FCM_PROJECT_ID}/messages:send`,
        {
          method: "POST",
          headers: {
            "Authorization": `Bearer ${accessToken}`,
            "Content-Type": "application/json",
          },
          body: JSON.stringify(message),
        }
      );

      if (response.ok) {
        return { delivered: true, unregistered: false };
      }

      const errorText = await response.text();
      // Bounded exponential backoff with jitter for transient FCM 429 / 503 throttling
      if ((response.status === 429 || response.status === 503 || response.status === 500) && attempt < maxAttempts - 1) {
        const retryAfterSec = Number(response.headers.get("Retry-After"));
        const baseDelayMs = Number.isFinite(retryAfterSec) && retryAfterSec > 0
          ? Math.min(retryAfterSec * 1000, 4000)
          : Math.min(250 * (2 ** attempt), 2000);
        const jitterMs = Math.floor(Math.random() * 200);
        await new Promise((resolve) => setTimeout(resolve, baseDelayMs + jitterMs));
        continue;
      }

      let errorPayload: Record<string, any> = {};
      try {
        const parsed = JSON.parse(errorText);
        if (parsed && typeof parsed === "object") errorPayload = parsed;
      } catch {
        // Keep the bounded raw error for diagnostics below.
      }
      const fcmError = errorPayload.error ?? {};
      const details = Array.isArray(fcmError.details) ? fcmError.details : [];
      const unregistered = details.some((detail: any) => detail?.errorCode === "UNREGISTERED") ||
        /NotRegistered|UNREGISTERED/i.test(String(fcmError.message ?? errorText));
      if (unregistered) {
        console.warn("FCM rejected an unregistered device token; it will be deactivated.");
      } else {
        console.error("FCM send rejected:", response.status, errorText.slice(0, 1000));
      }
      return { delivered: false, unregistered };
    }
    return { delivered: false, unregistered: false };
  } catch (error) {
    console.error("FCM send error:", error);
    return { delivered: false, unregistered: false };
  }
}

serve(async (req) => {
  // Handle CORS preflight
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: { "Access-Control-Allow-Origin": "*", "Access-Control-Allow-Headers": "authorization, apikey, content-type" } });
  }

  try {
    // Supabase Edge Gateway verifies this JWT before the handler runs
    // (verify_jwt=true). A project service_role key is a signed API JWT, not
    // an Auth user session; trust its verified role instead of calling getUser.
    const authHeader = req.headers.get("Authorization");
    if (!authHeader) {
      return new Response(JSON.stringify({ ok: false, error: "Missing authorization header" }), {
        status: 401,
        headers: { "Content-Type": "application/json", "Access-Control-Allow-Origin": "*" },
      });
    }
    const token = authHeader.replace(/^Bearer\s+/i, "");
    const claims = decodeVerifiedJwtPayload(token);
    const isTrustedServer = token === supabaseServiceKey ||
      (claims.role === "service_role" && claims.iss === "supabase");

    const supabase = createClient(supabaseUrl, supabaseServiceKey);
    const authResult = isTrustedServer
      ? { data: { user: null }, error: null }
      : await supabase.auth.getUser(token);
    const user = authResult.data.user;
    const authError = authResult.error;

    if (!isTrustedServer && (authError || !user)) {
      return new Response(JSON.stringify({ ok: false, error: "Invalid or expired token" }), {
        status: 401,
        headers: { "Content-Type": "application/json", "Access-Control-Allow-Origin": "*" },
      });
    }

    // Only Admin/approved Moderator/CR or the trusted ingestion worker may send.
    const profileResult = isTrustedServer
      ? { data: null }
      : await supabase
          .from("profiles")
          .select("role, college_id, college_name, course_id, course_name, semester, section, verified_role, is_moderator_approved, moderator_scope, is_suspended")
          .eq("id", user!.id)
          .single();
    const profile = profileResult.data;

    const isActiveProfile = profile != null && profile.is_suspended !== true;
    const isApprovedModerator = isActiveProfile && profile?.role === "MODERATOR" &&
      profile?.is_moderator_approved === true;
    const canSendCollegeNotifications = isTrustedServer || (isActiveProfile && (
      profile?.role === "SUPER_ADMIN" ||
      (profile?.role === "ADMIN" && profile?.verified_role === true) ||
      isApprovedModerator
    ));
    const isSectionCr = isActiveProfile && profile?.role === "CR" && profile?.verified_role === true;
    if (!canSendCollegeNotifications && !isSectionCr) {
      return new Response(JSON.stringify({ ok: false, error: "Admin or Moderator access required" }), {
        status: 403,
        headers: { "Content-Type": "application/json", "Access-Control-Allow-Origin": "*" },
      });
    }

    // Parse request body
    const body = await req.json();
    const { user_ids, section_key, title, body: notificationBody, category, target_type, target_id } = body;

    if (typeof title !== "string" || typeof notificationBody !== "string" || !title.trim() || !notificationBody.trim() || title.length > 120 || notificationBody.length > 1200) {
      return new Response(JSON.stringify({ ok: false, error: "Missing title or body" }), {
        status: 400,
        headers: { "Content-Type": "application/json", "Access-Control-Allow-Origin": "*" },
      });
    }

    let targetUserIds: string[] | null = null;
    const audienceTarget = body.audience_target;
    if (audienceTarget !== undefined) {
      const allowedKeys = new Set([
        "isEntireUniversity", "allCampuses", "campuses", "allCourses", "courseIds",
        "allSemesters", "semesters", "allSections", "sections"
      ]);
      const isRecord = audienceTarget !== null && typeof audienceTarget === "object" && !Array.isArray(audienceTarget);
      if (!isRecord || Object.keys(audienceTarget).some((key) => !allowedKeys.has(key))) {
        return new Response(JSON.stringify({ ok: false, error: "Invalid audience_target object." }), {
          status: 400, headers: { "Content-Type": "application/json", "Access-Control-Allow-Origin": "*" },
        });
      }
      const boolValue = (key: string) => audienceTarget[key] === true;
      const stringList = (key: string): string[] => Array.isArray(audienceTarget[key])
        ? [...new Set(audienceTarget[key].filter((value: unknown) => typeof value === "string" && value.trim()).map((value: string) => value.trim()))]
        : [];
      const numberList = (key: string): number[] => Array.isArray(audienceTarget[key])
        ? [...new Set(audienceTarget[key].filter((value: unknown) => typeof value === "number" && Number.isInteger(value)).map((value: number) => value))]
        : [];
      const isEntireUniversity = boolValue("isEntireUniversity");
      const allCampuses = boolValue("allCampuses");
      const allCourses = boolValue("allCourses");
      const allSemesters = boolValue("allSemesters");
      const allSections = boolValue("allSections");
      const campuses = stringList("campuses");
      const courseIds = stringList("courseIds");
      const semesters = numberList("semesters");
      const sections = stringList("sections").map((value) => value.toUpperCase());
      const allowedCampuses = new Set([
        "Birla Campus, Srinagar (Garhwal)",
        "Chauras Campus, Srinagar (Garhwal)"
      ]);
      const allowedCourses = new Set([
        "bsc_cs", "bsc_life", "bsc_phy", "bsc_chem", "bsc_math", "bsc_bot",
        "bsc_zoo", "bsc_micro", "bsc_biochem", "bsc_biotech", "bsc_geology",
        "bsc_stats", "bsc_geog", "bsc_anthro", "bsc_econ", "bsc_defence",
        "bsc_yogic", "bsc_forestry", "bsc_horti", "ba_hons", "ba_jmc",
        "bcom", "bba", "btech_cse", "btech_ece", "btech_it", "btech_me",
        "btech_ie", "bpharm", "bhm", "bed", "bped", "blib"
      ]);
      const malformed =
        ["allCampuses", "allCourses", "allSemesters", "allSections", "isEntireUniversity"]
          .some((key) => audienceTarget[key] !== undefined && typeof audienceTarget[key] !== "boolean") ||
        ["campuses", "courseIds", "semesters", "sections"]
          .some((key) => audienceTarget[key] !== undefined && !Array.isArray(audienceTarget[key])) ||
        (Array.isArray(audienceTarget.campuses) && audienceTarget.campuses.some((v: unknown) => typeof v !== "string" || !allowedCampuses.has(v))) ||
        (Array.isArray(audienceTarget.courseIds) && audienceTarget.courseIds.some((v: unknown) => typeof v !== "string" || !allowedCourses.has(v))) ||
        (Array.isArray(audienceTarget.semesters) && audienceTarget.semesters.some((v: unknown) => typeof v !== "number" || !Number.isInteger(v) || v < 1 || v > 8)) ||
        (Array.isArray(audienceTarget.sections) && audienceTarget.sections.some((v: unknown) => typeof v !== "string" || !["A", "B", "C"].includes(v.toUpperCase()))) ||
        (isEntireUniversity && (allCampuses || allCourses || allSemesters || allSections || campuses.length > 0 || courseIds.length > 0 || semesters.length > 0 || sections.length > 0));
      const validShape = isEntireUniversity ||
        ((allCampuses || campuses.length > 0) && (allCourses || courseIds.length > 0) &&
          (allSemesters || semesters.length > 0) && (allSections || sections.length > 0));
      if (malformed || !validShape) {
        return new Response(JSON.stringify({ ok: false, error: "Audience must specify valid campus, course, semester and section scopes." }), {
          status: 400, headers: { "Content-Type": "application/json", "Access-Control-Allow-Origin": "*" },
        });
      }

      if (isSectionCr) {
        const exact = !isEntireUniversity && !allCampuses && !allCourses && !allSemesters && !allSections &&
          campuses.length === 1 && campuses[0] === profile?.college_name &&
          courseIds.length === 1 && courseIds[0] === profile?.course_id &&
          semesters.length === 1 && semesters[0] === Number(profile?.semester) &&
          sections.length === 1 && sections[0] === String(profile?.section ?? "").toUpperCase();
        if (!exact) {
          return new Response(JSON.stringify({ ok: false, error: "CR notifications are restricted to their assigned section." }), {
            status: 403, headers: { "Content-Type": "application/json", "Access-Control-Allow-Origin": "*" },
          });
        }
      } else if (!canSendCollegeNotifications) {
        return new Response(JSON.stringify({ ok: false, error: "This role cannot publish hierarchical notifications." }), {
          status: 403, headers: { "Content-Type": "application/json", "Access-Control-Allow-Origin": "*" },
        });
      }

      const audienceRows = await fetchAllRows<{
        id: string; role: string; college_id: string | null; college_name: string | null;
        course_id: string | null; semester: number | null; section: string | null;
        is_suspended: boolean | null; is_moderator_approved: boolean | null; verified_role: boolean | null;
      }>((from, to) => {
        let query = supabase.from("profiles")
          .select("id, role, college_id, college_name, course_id, semester, section, is_suspended, is_moderator_approved, verified_role")
          .in("role", ["STUDENT", "MODERATOR", "CR", "SUPER_ADMIN"]);
        if (!isTrustedServer) query = query.eq("college_id", profile?.college_id ?? "");
        return query.order("id", { ascending: true }).range(from, to);
      });

      const matchesAcademicScope = (person: typeof audienceRows[number]) => {
        const campusMatch = allCampuses || campuses.includes(String(person.college_name ?? ""));
        const courseMatch = allCourses || courseIds.includes(String(person.course_id ?? ""));
        const semesterMatch = allSemesters || semesters.includes(Number(person.semester));
        const sectionMatch = allSections || sections.includes(String(person.section ?? "").toUpperCase());
        return isEntireUniversity || (campusMatch && courseMatch && semesterMatch && sectionMatch);
      };
      const studentIds = audienceRows
        .filter((person) => person.role === "STUDENT" && person.is_suspended !== true && matchesAcademicScope(person))
        .map((person) => person.id);
      const staffIds = audienceRows.filter((person) => {
        if (person.is_suspended === true) return false;
        if (person.role === "MODERATOR") {
          // Moderator/Core Team accounts are campus-wide because moderator_scope
          // is not currently populated in production. Never include unapproved moderators.
          return person.is_moderator_approved === true &&
            (isEntireUniversity || allCampuses || campuses.includes(String(person.college_name ?? "")));
        }
        if (person.role === "SUPER_ADMIN") {
          // Include active Super Admins within the selected university/campus audience.
          return isEntireUniversity || allCampuses || campuses.includes(String(person.college_name ?? ""));
        }
        if (person.role === "CR") {
          // CRs are included only when their verified section assignment intersects the target.
          return person.verified_role === true && matchesAcademicScope(person);
        }
        return false;
      }).map((person) => person.id);
      targetUserIds = [...new Set([...studentIds, ...staffIds])];
    } else {
      // Legacy clients can only use the exact section path for Moderators.
      // In particular, "global" must never become an implicit campus broadcast.
      if (isApprovedModerator && section_key === "global") {
        return new Response(JSON.stringify({ ok: false, error: "Update the app to use the new scoped notification audience." }), {
          status: 400, headers: { "Content-Type": "application/json", "Access-Control-Allow-Origin": "*" },
        });
      }
    // CRs may notify only students in their own assigned section. Admins and
    // Moderators may choose a broader audience, but every recipient is still
    // resolved from trusted student profiles in the sender's college.
    if (isSectionCr) {
      const ownSectionKey = `${profile?.college_id}_${profile?.course_id}_sem${profile?.semester}_sec${profile?.section}`;
      if (section_key !== ownSectionKey || (user_ids && Array.isArray(user_ids))) {
        return new Response(JSON.stringify({ ok: false, error: "CR notifications are restricted to the assigned section" }), {
          status: 403,
          headers: { "Content-Type": "application/json", "Access-Control-Allow-Origin": "*" },
        });
      }
    }

    // Resolve section-scoped recipients from trusted profile columns.
    // sectionKey format: college_course_semN_secX (course may contain underscores).
    targetUserIds = user_ids && Array.isArray(user_ids)
      ? [...new Set(user_ids.filter((id: unknown) => typeof id === "string"))]
      : null;

    if (typeof section_key === "string" && section_key !== "global") {
      const match = section_key.match(/^([^_]+)_(.+)_sem(\d+)_sec(.+)$/);
      if (!match) {
        return new Response(JSON.stringify({ ok: false, error: "Invalid section_key" }), {
          status: 400,
          headers: { "Content-Type": "application/json", "Access-Control-Allow-Origin": "*" },
        });
      }
      const [, collegeId, courseId, semesterText, section] = match;
      if (collegeId !== (profile?.college_id ?? "")) {
        return new Response(JSON.stringify({ ok: false, error: "Cross-college notification targeting is not allowed" }), {
          status: 403,
          headers: { "Content-Type": "application/json", "Access-Control-Allow-Origin": "*" },
        });
      }
      const sectionAudience = await fetchAllRows<{
        id: string; role: string; college_name: string | null; course_id: string | null;
        semester: number | null; section: string | null; is_suspended: boolean | null;
        is_moderator_approved: boolean | null; verified_role: boolean | null;
      }>((from, to) =>
        supabase.from("profiles")
          .select("id, role, college_name, course_id, semester, section, is_suspended, is_moderator_approved, verified_role")
          .eq("college_id", collegeId)
          .in("role", ["STUDENT", "MODERATOR", "CR", "SUPER_ADMIN"])
          .order("id", { ascending: true })
          .range(from, to)
      );
      const matchingCampuses = new Set(sectionAudience
        .filter((person) => person.role === "STUDENT" && person.is_suspended !== true &&
          person.course_id === courseId && Number(person.semester) === Number(semesterText) &&
          String(person.section ?? "").toUpperCase() === section.toUpperCase())
        .map((person) => String(person.college_name ?? "")));
      targetUserIds = sectionAudience.filter((person) => {
        if (person.is_suspended === true || !matchingCampuses.has(String(person.college_name ?? ""))) return false;
        if (person.role === "STUDENT") {
          return person.course_id === courseId && Number(person.semester) === Number(semesterText) &&
            String(person.section ?? "").toUpperCase() === section.toUpperCase();
        }
        if (person.role === "MODERATOR") return person.is_moderator_approved === true;
        if (person.role === "SUPER_ADMIN") return true;
        return person.role === "CR" && person.verified_role === true &&
          person.course_id === courseId && Number(person.semester) === Number(semesterText) &&
          String(person.section ?? "").toUpperCase() === section.toUpperCase();
      }).map((person) => person.id);
      if (targetUserIds.length === 0) {
        return new Response(JSON.stringify({ ok: true, message: "No users in target section", sent: 0, total: 0 }), {
          status: 200,
          headers: { "Content-Type": "application/json", "Access-Control-Allow-Origin": "*" },
        });
      }
    }

    // Resolve college-wide sends to eligible students and approved campus staff.
    // Explicit user_ids requests are separately constrained and never expanded.
    if (section_key === "global") {
      const collegeAudience = await fetchAllRows<{
        id: string; role: string; is_suspended: boolean | null;
        is_moderator_approved: boolean | null; verified_role: boolean | null;
      }>((from, to) =>
        supabase.from("profiles")
          .select("id, role, is_suspended, is_moderator_approved, verified_role")
          .eq("college_id", profile?.college_id ?? "")
          .in("role", ["STUDENT", "MODERATOR", "CR", "SUPER_ADMIN"])
          .order("id", { ascending: true })
          .range(from, to)
      );
      targetUserIds = collegeAudience.filter((person) =>
        person.is_suspended !== true &&
        (person.role === "STUDENT" || person.role === "SUPER_ADMIN" ||
          (person.role === "MODERATOR" && person.is_moderator_approved === true) ||
          (person.role === "CR" && person.verified_role === true))
      ).map((person) => person.id);
    } else if (targetUserIds !== null) {
      const validatedIds = new Set<string>();
      for (let offset = 0; offset < targetUserIds.length; offset += 500) {
        const idBatch = targetUserIds.slice(offset, offset + 500);
        const ids = await fetchStudentIds((from, to) => {
          let query = supabase.from("profiles").select("id").in("id", idBatch);
          if (target_type === "ACADEMIC_REVIEW") {
            // Academic review tasks are the only client-initiated explicit staff
            // notification. Super Admin may target approved HNBGU Moderators only;
            // an approved Moderator may send the return update only to the owner.
            if (profile?.role === "SUPER_ADMIN") {
              query = query
                .eq("role", "MODERATOR")
                .eq("college_id", profile?.college_id ?? "")
                .eq("is_moderator_approved", true)
                .eq("is_suspended", false);
            } else if (isApprovedModerator) {
              query = query
                .eq("id", "b2b52ade-0fcc-4e1d-9c39-ca284789c960")
                .eq("role", "SUPER_ADMIN")
                .eq("college_id", profile?.college_id ?? "")
                .eq("is_suspended", false);
            } else if (!isTrustedServer) {
              query = query.eq("id", "__no_allowed_academic_review_recipient__");
            }
          } else {
            // Existing explicit-user rules remain unchanged for every other
            // notification type; no caller can turn this into a broader broadcast.
            const mayTargetExplicitProfiles = isTrustedServer ||
              (profile?.role === "SUPER_ADMIN" && idBatch.every((id) => id === user?.id));
            if (!mayTargetExplicitProfiles) {
              query = query
                .eq("role", "STUDENT")
                .eq("college_id", profile?.college_id ?? "");
            }
          }
          return query.order("id", { ascending: true }).range(from, to);
        });
        ids.forEach((id) => validatedIds.add(id));
      }
      targetUserIds = [...validatedIds];
    } else {
      return new Response(JSON.stringify({ ok: false, error: "An explicit notification audience is required" }), {
        status: 400,
        headers: { "Content-Type": "application/json", "Access-Control-Allow-Origin": "*" },
      });
    }
    }

    // Optional durable inbox entry for a grouped digest. The stable key makes
    // repeated worker attempts idempotent and never creates one inbox row per notice.
    if (body.persist_inbox === true) {
      if (!isTrustedServer) {
        return new Response(JSON.stringify({ ok: false, error: "Only the trusted ingestion worker may persist automated digests." }), {
          status: 403, headers: { "Content-Type": "application/json", "Access-Control-Allow-Origin": "*" },
        });
      }
      const dedupeKey = String(body.dedupe_key || "");
      if (!/^[a-f0-9]{24,64}$/i.test(dedupeKey)) {
        return new Response(JSON.stringify({ ok: false, error: "A valid digest dedupe_key is required." }), {
          status: 400, headers: { "Content-Type": "application/json", "Access-Control-Allow-Origin": "*" },
        });
      }
      const createdAt = Date.now();
      const inboxRows = targetUserIds.map((userId) => ({
        id: "hnbgu_digest_" + dedupeKey + "_" + userId,
        user_id: userId,
        type: "ANNOUNCEMENT",
        title,
        body: notificationBody,
        target_type: target_type || "NOTICE",
        target_id: target_id || "",
        is_read: false,
        created_at: createdAt,
      }));
      for (let offset = 0; offset < inboxRows.length; offset += 500) {
        const { error } = await supabase.from("notifications").upsert(
          inboxRows.slice(offset, offset + 500),
          { onConflict: "id", ignoreDuplicates: true },
        );
        if (error) throw new Error("Could not persist notification digest: " + error.message);
      }
    }

    // Fetch tokens in bounded user batches and page each query. This avoids
    // PostgREST's 1,000-row default cap and URL limits for colleges with 4,000+ users.
    if (!targetUserIds || targetUserIds.length === 0) {
      return new Response(JSON.stringify({ ok: true, message: "No target users", sent: 0, total: 0 }), {
        status: 200,
        headers: { "Content-Type": "application/json", "Access-Control-Allow-Origin": "*" },
      });
    }
    const linkedNotice = String(target_type).toUpperCase() === "NOTICE" &&
      typeof target_id === "string" &&
      /^[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}$/i.test(target_id);
    // Read once per target, never once per student. Keep the original audience
    // check and inbox count. Only the device delivery list is reduced.
    const seen = new Set<string>();
    if (linkedNotice) {
      const [reads, inbox] = await Promise.all([
        fetchAllRows<{user_id: string}>((from, to) =>
          supabase.from("notice_reads").select("user_id").eq("notice_id", target_id)
            .order("user_id").range(from, to)),
        fetchAllRows<{user_id: string}>((from, to) =>
          supabase.from("notifications").select("user_id,id").eq("target_type", "NOTICE")
            .eq("target_id", target_id).eq("is_read", true).order("id").range(from, to)),
      ]);
      for (const row of reads) seen.add(row.user_id);
      for (const row of inbox) seen.add(row.user_id);
    }
    const recipients = targetUserIds.filter((id) => !seen.has(id));
    const tokens: Array<{ fcm_token: string; user_id: string }> = [];
    for (let offset = 0; offset < recipients.length; offset += 500) {
      const idBatch = recipients.slice(offset, offset + 500);
      const pageTokens = await fetchAllRows<{ fcm_token: string; user_id: string }>((from, to) =>
        supabase.from("device_tokens")
          .select("fcm_token, user_id")
          .eq("is_active", true)
          .in("user_id", idBatch)
          .order("id", { ascending: true })
          .range(from, to)
      );
      tokens.push(...pageTokens);
    }

    if (!tokens || tokens.length === 0) {
      return new Response(JSON.stringify({ ok: true, message: "No active device tokens found", sent: 0, inbox_count: body.persist_inbox === true ? targetUserIds.length : 0 }), {
        status: 200,
        headers: { "Content-Type": "application/json", "Access-Control-Allow-Origin": "*" },
      });
    }

    // Get FCM access token
    const fcmToken = await getFcmAccessToken();

    // Send notifications to all device tokens
    const dataPayload: Record<string, string> = {
      title,
      body: notificationBody,
      category: category || "notice",
      target_type: target_type || "",
      target_id: target_id || "",
      ...(typeof body.dedupe_key === "string" ? { dedupe_key: body.dedupe_key } : {}),
    };

    // The server-only digest path validates this key before writing the inbox.
    const receiptKey = body.persist_inbox === true && isTrustedServer ? String(body.dedupe_key) : null;
    const hashToken = async (token: string) => {
      const bytes = new TextEncoder().encode(receiptKey + ":" + token);
      const digest = await crypto.subtle.digest("SHA-256", bytes);
      return Array.from(new Uint8Array(digest), b => b.toString(16).padStart(2, "0")).join("");
    };
    let sentCount = 0;
    let failedCount = 0;
    let invalidTokenCount = 0;
    for (let offset = 0; offset < tokens.length; offset += 100) {
      const batch = tokens.slice(offset, offset + 100);
      const hashes = receiptKey ? await Promise.all(batch.map(d => hashToken(d.fcm_token))) : [];
      const accepted = new Set<string>();
      if (receiptKey) {
        const { data, error } = await supabase.from("monitor_push_receipts")
          .select("token_hash").eq("digest_key", receiptKey).in("token_hash", hashes);
        if (error) throw error;
        for (const receipt of data || []) accepted.add(receipt.token_hash);
      }
      const results = await Promise.allSettled(
        batch.map(async (device, index) => {
          const prior = receiptKey !== null && accepted.has(hashes[index]);
          const result = prior ? { delivered: true, unregistered: false }
            : await sendFcmMessage(fcmToken, device.fcm_token, title, notificationBody,
              linkedNotice ? { ...dataPayload, recipient_uid: device.user_id } : dataPayload);
          return { device, index, result, prior };
        })
      );
      const receipts: { digest_key: string; token_hash: string }[] = [];
      for (const result of results) {
        if (result.status !== "fulfilled") {
          failedCount++;
          continue;
        }
        const { device, result: delivery } = result.value;
        if (delivery.delivered) {
          if (receiptKey && !result.value.prior) {
            receipts.push({ digest_key: receiptKey, token_hash: hashes[result.value.index] });
          }
          sentCount++;
          continue;
        }
        if (delivery.unregistered) {
          const { error: deactivateError } = await supabase
            .from("device_tokens")
            .update({ is_active: false, updated_at: Date.now() })
            .eq("user_id", device.user_id)
            .eq("fcm_token", device.fcm_token);
          if (deactivateError) {
            console.error("Could not deactivate unregistered FCM token:", deactivateError.message);
            failedCount++;
          } else {
            invalidTokenCount++;
          }
          continue;
        }
        failedCount++;
      }
      if (receipts.length) {
        const { error } = await supabase.from("monitor_push_receipts")
          .upsert(receipts, { onConflict: "digest_key,token_hash", ignoreDuplicates: true });
        if (error) throw error;
      }
    }

    const allDeliveriesResolved = failedCount === 0;
    return new Response(JSON.stringify({
      ok: allDeliveriesResolved,
      message: `Sent ${sentCount}/${tokens.length} notifications`,
      sent: sentCount,
      failed: failedCount,
      invalid_tokens: invalidTokenCount,
      inbox_count: body.persist_inbox === true ? targetUserIds.length : 0,
      total: tokens.length,
    }), {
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
