// Supabase-backed outbox queue (free-tier alternative to Cloudflare Queues).
// Jobs are written by the form endpoints and drained by /api/queue/drain, which
// forwards them to QUEUE_WEBHOOK_URL. If the table or consumer is missing the
// helpers fail soft and the request path is unaffected.
import { supabase } from './formkit.js';

export async function enqueue(env, kind, payload) {
  try {
    const res = await supabase(env, 'public_jobs', {
      method: 'POST',
      body: JSON.stringify({ kind, payload }),
      headers: { Prefer: 'return=minimal' },
    });
    return res.ok;
  } catch {
    return false;
  }
}

export async function claimJobs(env, limit = 20) {
  const nowIso = new Date().toISOString();
  try {
    const res = await supabase(
      env,
      `public_jobs?status=eq.queued&run_after=lte.${encodeURIComponent(nowIso)}&select=id,kind,payload&order=run_after.asc&limit=${limit}`,
    );
    if (!res.ok) return [];
    const rows = await res.json().catch(() => []);
    return Array.isArray(rows) ? rows : [];
  } catch {
    return [];
  }
}

export async function markJob(env, id, status, error) {
  const body = { status, updated_at: new Date().toISOString() };
  if (error) body.last_error = String(error).slice(0, 500);
  try {
    await supabase(env, `public_jobs?id=eq.${id}`, {
      method: 'PATCH',
      body: JSON.stringify(body),
      headers: { Prefer: 'return=minimal' },
    });
  } catch {
    /* best effort */
  }
}
