import { dispatchDiagnostic, runScheduledTick } from "./sentinel.js";

export {
  WATCH_PAGES,
  STATE_KEY,
  evaluateDispatch,
  runScheduledTick,
} from "./sentinel.js";
export { createAppJwt, dispatchWorkflow } from "./github.js";

function safeEqual(left, right) {
  if (typeof left !== "string" || typeof right !== "string") return false;
  const a = new TextEncoder().encode(left);
  const b = new TextEncoder().encode(right);
  if (a.length !== b.length) return false;
  let difference = 0;
  for (let index = 0; index < a.length; index += 1) {
    difference |= a[index] ^ b[index];
  }
  return difference === 0;
}

const notFound = () => new Response("Not found", {
  status: 404,
  headers: { "content-type": "text/plain; charset=utf-8", "x-content-type-options": "nosniff" },
});

export async function handleFetch(request, env, { fetchImpl = fetch, nowMs = Date.now() } = {}) {
  const url = new URL(request.url);
  if (request.method !== "POST" || url.pathname !== "/diag") return notFound();

  const expected = env.SENTINEL_DIAG_KEY || "";
  if (!expected) return notFound();
  const provided = request.headers.get("x-sentinel-key") || "";
  if (!safeEqual(provided, expected)) return notFound();

  try {
    const result = await dispatchDiagnostic({
      env,
      kv: env.SENTINEL_STATE,
      fetchImpl,
      nowMs,
    });
    return Response.json({ accepted: true, status: result.status });
  } catch (error) {
    const message = error && typeof error.message === "string" ? error.message : String(error);
    return Response.json({ accepted: false, error: message.slice(0, 300) }, { status: 502 });
  }
}

export default {
  async scheduled(event, env, ctx) {
    const work = runScheduledTick({
      env,
      kv: env.SENTINEL_STATE,
      fetchImpl: fetch,
      nowMs: Date.now(),
    });
    if (ctx && typeof ctx.waitUntil === "function") {
      ctx.waitUntil(work);
    } else {
      await work;
    }
  },
  fetch(request, env) {
    return handleFetch(request, env, { fetchImpl: fetch, nowMs: Date.now() });
  },
};
