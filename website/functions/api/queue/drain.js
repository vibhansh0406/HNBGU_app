// POST /api/queue/drain — process due outbox jobs and deliver them.
// Delivery: Telegram (TELEGRAM_BOT_TOKEN + TELEGRAM_CHAT_ID) preferred, else a
// generic QUEUE_WEBHOOK_URL. Failed deliveries retry with exponential backoff
// (up to 5 attempts) before being marked failed.
// Auth: fail-closed. Requires `?key=DIGEST_KEY` (used by the QStash schedule)
// or `x-drain-secret: QUEUE_DRAIN_SECRET`.
import { claimJobs, markJob, retryOrFail } from '../../_lib/queue.js';

const reply = (obj, status = 200) =>
  new Response(JSON.stringify(obj), {
    status,
    headers: { 'content-type': 'application/json', 'cache-control': 'no-store' },
  });

function jobText(job) {
  const lines = [`CampusOne · ${job.kind}`];
  const payload = job.payload && typeof job.payload === 'object' ? job.payload : {};
  for (const [key, value] of Object.entries(payload)) {
    if (value === undefined || value === null || value === '') continue;
    if (typeof value === 'object') {
      const parts = [];
      for (const [k, v] of Object.entries(value)) {
        if (v === undefined || v === null || v === '') continue;
        parts.push(`${k}: ${v}`);
      }
      lines.push(`${key}: ${parts.length ? parts.join(', ') : '{empty}'}`);
    } else {
      lines.push(`${key}: ${value}`);
    }
  }
  return lines.join('\n').slice(0, 3500);
}

async function deliver(env, job) {
  if (env.TELEGRAM_BOT_TOKEN && env.TELEGRAM_CHAT_ID) {
    const res = await fetch(`https://api.telegram.org/bot${env.TELEGRAM_BOT_TOKEN}/sendMessage`, {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({
        chat_id: env.TELEGRAM_CHAT_ID,
        text: jobText(job),
        disable_web_page_preview: true,
      }),
    });
    return res.ok;
  }
  if (env.QUEUE_WEBHOOK_URL) {
    const res = await fetch(env.QUEUE_WEBHOOK_URL, {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ kind: job.kind, payload: job.payload }),
    });
    return res.ok;
  }
  return null;
}

export async function onRequestPost(context) {
  const { env, request } = context;
  const key = new URL(request.url).searchParams.get('key') || '';
  const header = request.headers.get('x-drain-secret') || '';
  const secretOk = Boolean(env.QUEUE_DRAIN_SECRET) && header === env.QUEUE_DRAIN_SECRET;
  const keyOk = Boolean(env.DIGEST_KEY) && key === env.DIGEST_KEY;
  if (!env.QUEUE_DRAIN_SECRET && !env.DIGEST_KEY) {
    return reply({ status: 'error', reason: 'drain secret not configured' }, 503);
  }
  if (!secretOk && !keyOk) return reply({ status: 'forbidden' }, 403);

  const configured = (env.TELEGRAM_BOT_TOKEN && env.TELEGRAM_CHAT_ID) || env.QUEUE_WEBHOOK_URL;
  if (!configured) {
    return reply({ status: 'skipped', reason: 'no consumer configured' }, 503);
  }

  const jobs = await claimJobs(env, 20);
  let done = 0;
  let retried = 0;
  let failed = 0;
  for (const job of jobs) {
    try {
      const ok = await deliver(env, job);
      if (ok) {
        await markJob(env, job.id, 'done');
        done += 1;
      } else {
        await retryOrFail(env, job.id, job.attempts, 'delivery returned non-ok');
        if (Number(job.attempts || 0) + 1 >= 5) failed += 1;
        else retried += 1;
      }
    } catch (err) {
      await retryOrFail(env, job.id, job.attempts, err && err.message ? err.message : 'error');
      if (Number(job.attempts || 0) + 1 >= 5) failed += 1;
      else retried += 1;
    }
  }
  return reply({ status: 'ok', processed: jobs.length, done, retried, failed });
}

export async function onRequest(context) {
  if (context.request.method !== 'POST') return reply({ status: 'error', message: 'POST only' }, 405);
  return onRequestPost(context);
}
