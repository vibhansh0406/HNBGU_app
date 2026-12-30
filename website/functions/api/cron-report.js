// POST /api/cron-report?key=... — sends the HNBGU monitor cron report to Telegram.
// Scheduled by QStash 4x daily: 12 AM, 6 AM, 12 PM, 6 PM IST.
import { tgSendHtml } from '../_lib/telegram.js';

const json = (obj, status = 200) =>
  new Response(JSON.stringify(obj), { status, headers: { 'content-type': 'application/json', 'cache-control': 'no-store' } });

export async function onRequestPost(context) {
  const { request, env } = context;
  const key = new URL(request.url).searchParams.get('key');
  if (!env.DIGEST_KEY || key !== env.DIGEST_KEY) return json({ ok: false }, 403);

  const reportKey = env.SENTINEL_REPORT_KEY;
  const reportUrl = env.SENTINEL_REPORT_URL;
  if (!reportKey || !reportUrl) {
    return json({ ok: false, error: 'Sentinel report not configured' }, 503);
  }

  try {
    const r = await fetch(reportUrl, {
      method: 'GET',
      headers: { 'x-sentinel-key': reportKey, 'accept': 'application/json' },
    });
    if (!r.ok) return json({ ok: false, error: `Sentinel report HTTP ${r.status}` }, 502);
    const body = await r.json().catch(() => null);
    if (!body || !body.brief) return json({ ok: false, error: 'Sentinel report empty' }, 502);

    const sent = await tgSendHtml(env, body.brief);
    return json({ ok: true, sent });
  } catch (err) {
    return json({ ok: false, error: String(err.message || err) }, 502);
  }
}

export async function onRequest(context) {
  if (context.request.method !== 'POST') return json({ ok: false }, 405);
  return onRequestPost(context);
}
