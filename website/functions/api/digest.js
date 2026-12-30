// POST /api/digest?key=... — daily summary pushed to the owner via Telegram.
// Scheduled by QStash; guarded by DIGEST_KEY in the query string.
import { tgSend, sbCount } from '../_lib/telegram.js';

const json = (obj, status = 200) =>
  new Response(JSON.stringify(obj), { status, headers: { 'content-type': 'application/json', 'cache-control': 'no-store' } });

function stripHtml(html) {
  return String(html == null ? '' : html)
    .replace(/<[^>]*>/g, '')
    .replace(/&amp;/g, '&')
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&quot;/g, '"')
    .replace(/\s+/g, ' ')
    .trim();
}

async function cronSummary(env) {
  const reportKey = env.SENTINEL_REPORT_KEY;
  const reportUrl = env.SENTINEL_REPORT_URL;
  if (!reportKey || !reportUrl) return '';
  try {
    const r = await fetch(reportUrl, {
      method: 'GET',
      headers: { 'x-sentinel-key': reportKey, 'accept': 'application/json' },
    });
    if (!r.ok) return '';
    const body = await r.json().catch(() => null);
    if (!body || !body.brief) return '';
    return stripHtml(body.brief);
  } catch {
    return '';
  }
}

export async function onRequestPost(context) {
  const { request, env } = context;
  const key = new URL(request.url).searchParams.get('key');
  if (!env.DIGEST_KEY || key !== env.DIGEST_KEY) return json({ ok: false }, 403);

  const [subs, reviews, reports, roles, queued, cron] = await Promise.all([
    sbCount(env, 'public_early_access_submissions'),
    sbCount(env, 'public_app_reviews'),
    sbCount(env, 'content_reports'),
    sbCount(env, 'role_requests'),
    sbCount(env, 'public_jobs', '&status=eq.queued'),
    cronSummary(env),
  ]);
  const cronLine = cron ? `\n• HNBGU monitor: ${cron}` : '';
  const text = `CampusOne daily digest
• early access: ${subs ?? '?'}
• reviews: ${reviews ?? '?'}
• content reports: ${reports ?? '?'}
• role requests: ${roles ?? '?'}
• queue pending: ${queued ?? '?'}${cronLine}`;
  const sent = await tgSend(env, text);
  return json({ ok: true, sent });
}

export async function onRequest(context) {
  if (context.request.method !== 'POST') return json({ ok: false }, 405);
  return onRequestPost(context);
}
