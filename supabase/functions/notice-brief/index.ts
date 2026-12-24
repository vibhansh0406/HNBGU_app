import { serve } from "https://deno.land/std@0.177.0/http/server.ts";
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const supabaseUrl = Deno.env.get("SUPABASE_URL")!;
const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;
const groqKey = Deno.env.get("GROQ_API_KEY") || "";
const openRouterKey = Deno.env.get("OPENROUTER_API_KEY") || "";
const groqModel = Deno.env.get("NOTICE_BRIEF_GROQ_MODEL") || "llama-3.3-70b-versatile";
const openRouterModel = Deno.env.get("NOTICE_BRIEF_OPENROUTER_MODEL") || "meta-llama/llama-3.3-70b-instruct:free";

const supabase = createClient(supabaseUrl, serviceKey);
const hits = new Map<string, number[]>();

function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json", "cache-control": "no-store" },
  });
}

function normalize(value: string): string {
  return value.toLowerCase().replace(/\s+/g, " ").trim();
}

function rateLimited(userId: string): boolean {
  const now = Date.now();
  const fresh = (hits.get(userId) || []).filter((t) => now - t < 3_600_000);
  fresh.push(now);
  hits.set(userId, fresh);
  if (hits.size > 2000) {
    for (const [key, values] of hits) {
      if (!values.some((t) => t >= now - 3_600_000)) hits.delete(key);
    }
  }
  return fresh.length > 5;
}

function parseBrief(content: string, noticeBody: string) {
  const cleaned = content.trim().replace(/^```(?:json)?/i, "").replace(/```$/, "").trim();
  const start = cleaned.indexOf("{");
  const end = cleaned.lastIndexOf("}");
  if (start < 0 || end <= start) return null;
  let raw: Record<string, unknown>;
  try {
    raw = JSON.parse(cleaned.slice(start, end + 1));
  } catch {
    return null;
  }
  const summary = String(raw.summary ?? "").trim();
  if (summary.length < 20 || summary.length > 1200) return null;
  const citations = Array.isArray(raw.citations)
    ? raw.citations.map((v) => String(v).trim()).filter(Boolean).slice(0, 6)
    : [];
  if (citations.length === 0) return null;
  const normalizedBody = normalize(noticeBody);
  if (citations.some((c) => normalize(c).length < 12 || !normalizedBody.includes(normalize(c)))) {
    return null;
  }
  const list = (value: unknown) =>
    Array.isArray(value)
      ? value.map((v) => String(v).trim()).filter(Boolean).slice(0, 8)
      : [];
  return {
    summary,
    deadlines: list(raw.deadlines),
    eligibility: list(raw.eligibility),
    action: String(raw.action ?? "").trim().slice(0, 600),
    citations,
    language: String(raw.language ?? "en").slice(0, 8),
  };
}

async function callAi(prompt: string): Promise<string> {
  if (groqKey) {
    const res = await fetch("https://api.groq.com/openai/v1/chat/completions", {
      method: "POST",
      headers: { "content-type": "application/json", authorization: `Bearer ${groqKey}` },
      body: JSON.stringify({
        model: groqModel,
        temperature: 0.1,
        max_tokens: 700,
        response_format: { type: "json_object" },
        messages: [
          { role: "system", content: "Return only valid JSON. Never invent facts." },
          { role: "user", content: prompt },
        ],
      }),
    });
    if (!res.ok) throw new Error(`AI provider HTTP ${res.status}`);
    const data = await res.json();
    return String(data?.choices?.[0]?.message?.content ?? "");
  }
  if (openRouterKey) {
    const res = await fetch("https://openrouter.ai/api/v1/chat/completions", {
      method: "POST",
      headers: { "content-type": "application/json", authorization: `Bearer ${openRouterKey}` },
      body: JSON.stringify({
        model: openRouterModel,
        temperature: 0.1,
        max_tokens: 700,
        messages: [
          { role: "system", content: "Return only valid JSON. Never invent facts." },
          { role: "user", content: prompt },
        ],
      }),
    });
    if (!res.ok) throw new Error(`AI provider HTTP ${res.status}`);
    const data = await res.json();
    return String(data?.choices?.[0]?.message?.content ?? "");
  }
  throw new Error("No AI provider key is configured");
}

serve(async (req) => {
  if (req.method !== "POST") return json({ ok: false, error: "Method not allowed" }, 405);
  try {
    const auth = req.headers.get("authorization") || "";
    const token = auth.replace(/^Bearer\s+/i, "");
    if (!token) return json({ ok: false, error: "Sign in required" }, 401);
    const { data: { user }, error } = await supabase.auth.getUser(token);
    if (error || !user) return json({ ok: false, error: "Invalid session" }, 401);
    if (rateLimited(user.id)) return json({ ok: false, error: "Too many AI briefs. Try again later." }, 429);

    const payload = await req.json().catch(() => null);
    if (!payload || typeof payload !== "object") return json({ ok: false, error: "Invalid request" }, 400);
    const title = String(payload.title ?? "").trim().slice(0, 300);
    const noticeBody = String(payload.body ?? "").trim().slice(0, 12_000);
    const language = String(payload.language ?? "en").slice(0, 8);
    if (!title || noticeBody.length < 80) return json({ ok: false, error: "Notice is too short to brief" }, 400);

    const prompt = [
      "Create a short, strictly grounded brief of this official campus notice.",
      "Use only facts explicitly present in the notice. Do not guess dates, eligibility, fees or venues.",
      "Return JSON with exactly: summary (2-4 sentences), deadlines (array of strings), eligibility (array of strings), action (one sentence), citations (array of exact sentences copied from the notice), language.",
      "Every citation must be a verbatim sentence from the notice. If a fact is not stated, omit it.",
      `Language: ${language}`,
      `TITLE: ${title}`,
      `NOTICE: ${noticeBody}`,
    ].join("\n");

    const content = await callAi(prompt);
    const brief = parseBrief(content, noticeBody);
    if (!brief) return json({ ok: false, error: "AI brief could not be verified against the notice" }, 422);
    return json({ ok: true, brief: { ...brief, generatedAtMillis: Date.now() } });
  } catch (error) {
    console.error("notice-brief failed", error instanceof Error ? error.message : "unknown");
    return json({ ok: false, error: "AI brief is temporarily unavailable" }, 503);
  }
});
