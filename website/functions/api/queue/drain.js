// POST /api/queue/drain — process due outbox jobs by forwarding them to the
// configured consumer (QUEUE_WEBHOOK_URL). Requires QUEUE_DRAIN_SECRET and
// fails closed when it is not configured. Intended to be called by a free
// scheduled trigger (Worker Cron Trigger or a GitHub Actions schedule).
import { claimJobs, markJob } from '../../_lib/queue.js';

const reply = (obj, status = 200) =>
  new Response(JSON.stringify(obj), {
    status,
    headers: { 'content-type': 'application/json', 'cache-control': 'no-store' },
  });

export async function onRequestPost(context) {
  const { env, request } = context;
  const secret = env.QUEUE_DRAIN_SECRET;
  const provided = request.headers.get('x-drain-secret');
  if (!secret || !provided || provided !== secret) {
    return reply({ status: 'forbidden' }, 403);
  }
  if (!env.QUEUE_WEBHOOK_URL) {
    return reply({ status: 'skipped', reason: 'QUEUE_WEBHOOK_URL not configured' }, 503);
  }

  const jobs = await claimJobs(env, 20);
  let done = 0;
  let failed = 0;
  for (const job of jobs) {
    await markJob(env, job.id, 'running');
    try {
      const res = await fetch(env.QUEUE_WEBHOOK_URL, {
        method: 'POST',
        headers: { 'content-type': 'application/json' },
        body: JSON.stringify({ kind: job.kind, payload: job.payload }),
      });
      if (res.ok) {
        await markJob(env, job.id, 'done');
        done += 1;
      } else {
        await markJob(env, job.id, 'failed', `http ${res.status}`);
        failed += 1;
      }
    } catch (err) {
      await markJob(env, job.id, 'failed', err && err.message ? err.message : 'error');
      failed += 1;
    }
  }
  return reply({ status: 'ok', processed: jobs.length, done, failed });
}

export async function onRequest(context) {
  if (context.request.method !== 'POST') return reply({ status: 'error', message: 'POST only' }, 405);
  return onRequestPost(context);
}
