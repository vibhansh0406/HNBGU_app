import { supabase } from './formkit.js';

export function queueEnabled(env) {
  return Boolean(
    env &&
      (env.QUEUE_WEBHOOK_URL || (env.TELEGRAM_BOT_TOKEN && env.TELEGRAM_CHAT_ID)),
  );
}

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

// Selects due queued jobs and claims each one with an atomic status transition
// (queued -> running), so concurrent drains can never deliver the same job twice.
// Jobs stuck in 'running' for over 15 minutes (crashed worker) are requeued first.
export async function claimJobs(env, limit = 20) {
  const nowMs = Date.now();
  try {
    const staleIso = new Date(nowMs - 15 * 60 * 1000).toISOString();
    await supabase(
      env,
      `public_jobs?status=eq.running&updated_at=lt.${encodeURIComponent(staleIso)}`,
      {
        method: 'PATCH',
        body: JSON.stringify({
          status: 'queued',
          last_error: 'Requeued stale running job',
          updated_at: new Date(nowMs).toISOString(),
        }),
        headers: { Prefer: 'return=minimal' },
      },
    );
  } catch {
    /* best effort */
  }

  const nowIso = new Date(nowMs).toISOString();
  try {
    const res = await supabase(
      env,
      `public_jobs?status=eq.queued&run_after=lte.${encodeURIComponent(nowIso)}&select=id,kind,payload,attempts&order=run_after.asc&limit=${limit}`,
    );
    if (!res.ok) return [];
    const rows = await res.json().catch(() => []);
    if (!Array.isArray(rows)) return [];

    const claimed = [];
    for (const job of rows) {
      try {
        const claim = await supabase(
          env,
          `public_jobs?id=eq.${encodeURIComponent(job.id)}&status=eq.queued`,
          {
            method: 'PATCH',
            body: JSON.stringify({ status: 'running', updated_at: new Date().toISOString() }),
            headers: { Prefer: 'return=representation' },
          },
        );
        if (!claim.ok) continue;
        const updated = await claim.json().catch(() => []);
        if (Array.isArray(updated) && updated.length > 0) claimed.push(job);
      } catch {
        /* skip job this run; next drain retries */
      }
    }
    return claimed;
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

// Exponential backoff: 2^attempts minutes (capped at 60), up to 5 attempts.
export async function retryOrFail(env, id, attempts, error) {
  const max = 5;
  const next = Number(attempts || 0) + 1;
  const patch = {
    attempts: next,
    last_error: String(error || 'delivery failed').slice(0, 500),
    updated_at: new Date().toISOString(),
  };
  if (next >= max) {
    patch.status = 'failed';
  } else {
    const delaySec = Math.min(3600, Math.pow(2, next) * 60);
    patch.status = 'queued';
    patch.run_after = new Date(Date.now() + delaySec * 1000).toISOString();
  }
  try {
    await supabase(env, `public_jobs?id=eq.${id}`, {
      method: 'PATCH',
      body: JSON.stringify(patch),
      headers: { Prefer: 'return=minimal' },
    });
  } catch {
    /* best effort */
  }
}
