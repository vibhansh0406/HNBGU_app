// POST /api/telegram/webhook — owner-only two-way control bot (HTML replies).
// Security: fail-closed Telegram secret + owner chat check; every reply goes
// only to TELEGRAM_CHAT_ID. Strangers get a silent 200 "ok".
import { tgSendHtml, sbCount, esc } from '../../_lib/telegram.js';

const HELP = [
  '<b>CampusOne bot</b>',
  '<b>System</b>',
  '/status · /stats · /queue · /retry · /monitor · /cron · /alerts · /version',
  '<b>Moderation</b>',
  '/pending · /roles · /reports',
  '/approve &lt;id&gt; · /reject &lt;id&gt;',
  '/dismiss &lt;id&gt; · /hide &lt;id&gt;',
  '<b>Analytics</b>',
  '/today · /pageviews · /visitors · /live',
  '/top · /countries · /sessions · /reviews',
  '<b>Control</b>',
  '/pause · /resume',
  '/help',
].join('\n');

const ok = () => new Response('ok');
const num = (v) => (v == null ? '—' : `<b>${esc(v)}</b>`);
const clip = (v, n) => {
  const s = String(v == null ? '' : v).replace(/\s+/g, ' ').trim();
  return s.length > n ? s.slice(0, n - 1) + '…' : s;
};
const shortId = (id) => String(id || '').slice(0, 8);

// Accepts epoch ms, epoch seconds, numeric strings or ISO timestamps.
function fmtIst(v) {
  let ms;
  if (typeof v === 'string' && !/^\d+$/.test(v)) ms = Date.parse(v);
  else {
    ms = Number(v);
    if (Number.isFinite(ms) && ms > 0 && ms < 1e11) ms *= 1000;
  }
  if (!Number.isFinite(ms) || ms <= 0) return '—';
  try {
    return new Intl.DateTimeFormat('en-IN', {
      timeZone: 'Asia/Kolkata',
      day: '2-digit',
      month: 'short',
      hour: '2-digit',
      minute: '2-digit',
      hour12: true,
    }).format(new Date(ms));
  } catch {
    return new Date(ms).toISOString().slice(0, 16).replace('T', ' ') + ' UTC';
  }
}

// Supabase PostgREST helper with the service-role key (server-side only).
async function sb(env, path, opts = {}) {
  const base = String(env.SUPABASE_URL || '').replace(/\/$/, '');
  if (!base || !env.SUPABASE_SERVICE_ROLE_KEY) return { ok: false, status: 0, data: null };
  const headers = {
    apikey: env.SUPABASE_SERVICE_ROLE_KEY,
    Authorization: `Bearer ${env.SUPABASE_SERVICE_ROLE_KEY}`,
  };
  if (opts.body !== undefined) headers['content-type'] = 'application/json';
  if (opts.prefer) headers.Prefer = opts.prefer;
  try {
    const res = await fetch(`${base}/rest/v1/${path}`, {
      method: opts.method || 'GET',
      headers,
      body: opts.body !== undefined ? JSON.stringify(opts.body) : undefined,
    });
    if (!res.ok) return { ok: false, status: res.status, data: null };
    const text = await res.text();
    let data = null;
    if (text) {
      try {
        data = JSON.parse(text);
      } catch {
        data = null;
      }
    }
    return { ok: true, status: res.status, data };
  } catch {
    return { ok: false, status: 0, data: null };
  }
}

// Call a Supabase RPC with the service-role key (server-side only).
async function rpc(env, fn, body) {
  try {
    const base = String(env.SUPABASE_URL).replace(/\/$/, '');
    const res = await fetch(`${base}/rest/v1/rpc/${fn}`, {
      method: 'POST',
      headers: {
        apikey: env.SUPABASE_SERVICE_ROLE_KEY,
        Authorization: `Bearer ${env.SUPABASE_SERVICE_ROLE_KEY}`,
        'content-type': 'application/json',
      },
      body: JSON.stringify(body || {}),
    });
    if (!res.ok) return null;
    return await res.json().catch(() => null);
  } catch {
    return null;
  }
}

async function hogql(env, sql) {
  const key = env.POSTHOG_API_KEY;
  const project = env.POSTHOG_PROJECT_ID;
  if (!key || !project) return null;
  const host = (env.POSTHOG_HOST || 'https://us.i.posthog.com').replace('.i.posthog.com', '.posthog.com');
  try {
    const res = await fetch(`${host}/api/projects/${project}/query/`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${key}`, 'content-type': 'application/json' },
      // force_blocking skips PostHog's ~5 min query cache so repeated bot commands show fresh numbers.
      body: JSON.stringify({ query: { kind: 'HogQLQuery', query: sql }, refresh: 'force_blocking' }),
    });
    if (!res.ok) return null;
    const data = await res.json().catch(() => null);
    return data && Array.isArray(data.results) ? data.results : null;
  } catch {
    return null;
  }
}

const pv24 = "select count() from events where event = '$pageview' and timestamp >= now() - interval 1 day";
const pv7 = "select count() from events where event = '$pageview' and timestamp >= now() - interval 7 day";

async function fetchHealth(origin) {
  try {
    const r = await fetch(`${origin}/api/health`, { headers: { accept: 'application/json' } });
    if (!r.ok && r.status !== 503) return null;
    return await r.json().catch(() => null);
  } catch {
    return null;
  }
}

async function statusText(env, origin) {
  const [health, monitor] = await Promise.all([fetchHealth(origin), rpc(env, 'service_monitor_state', {})]);
  if (!health) return '🔴 <b>Status:</b> unreachable';
  const dot = (v) => (v === 'up' ? '🟢' : v === 'n/a' ? '⚪' : '🔴');
  const lines = [
    '<b>Status</b>',
    `${dot(health.database)} database: ${esc(health.database)}`,
    `${dot(health.cache)} cache: ${esc(health.cache)}`,
    `${dot(health.api)} api: ${esc(health.api)}`,
  ];
  if (monitor) lines.push(`${monitor.paused ? '⏸' : '🟢'} monitor: ${monitor.paused ? 'paused' : 'active'}`);
  lines.push(`<i>${esc(health.checked_at || '')}</i>`);
  return lines.join('\n');
}

async function statsText(env) {
  const [subs, reviews, reports, roles, queued] = await Promise.all([
    sbCount(env, 'public_early_access_submissions'),
    sbCount(env, 'public_app_reviews'),
    sbCount(env, 'content_reports'),
    sbCount(env, 'role_requests'),
    sbCount(env, 'public_jobs', '&status=eq.queued'),
  ]);
  return [
    '<b>Stats</b>',
    `• early access: ${num(subs)}`,
    `• reviews: ${num(reviews)}`,
    `• content reports: ${num(reports)}`,
    `• role requests: ${num(roles)}`,
    `• queue pending: ${num(queued)}`,
  ].join('\n');
}

async function queueText(env) {
  const [queued, running, failed] = await Promise.all([
    sbCount(env, 'public_jobs', '&status=eq.queued'),
    sbCount(env, 'public_jobs', '&status=eq.running'),
    sbCount(env, 'public_jobs', '&status=eq.failed'),
  ]);
  return `<b>Queue</b>\n• pending: ${num(queued)}\n• running: ${num(running)}\n• failed: ${num(failed)}`;
}

async function triggerDrain(env, origin) {
  if (!env.DIGEST_KEY) return null;
  try {
    const r = await fetch(`${origin}/api/queue/drain?key=${encodeURIComponent(env.DIGEST_KEY)}`, {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
    });
    if (!r.ok) return null;
    return await r.json().catch(() => null);
  } catch {
    return null;
  }
}

async function retryText(env, origin) {
  const nowIso = new Date().toISOString();
  const res = await sb(env, 'public_jobs?status=eq.failed', {
    method: 'PATCH',
    body: { status: 'queued', attempts: 0, run_after: nowIso, last_error: null, updated_at: nowIso },
    prefer: 'return=representation',
  });
  if (!res.ok) return '⚠️ Could not retry failed jobs';
  const n = Array.isArray(res.data) ? res.data.length : 0;
  if (!n) return '<b>Queue:</b> no failed jobs ✅';
  const drain = await triggerDrain(env, origin);
  const again = Number(drain && drain.failed ? drain.failed : 0);
  const tail =
    drain && drain.status === 'ok'
      ? `delivered <b>${esc(drain.done ?? 0)}</b> now${again ? `, ${esc(again)} failed again` : ''}`
      : 'drain runs within 5 min';
  return `Retried ${num(n)} failed job(s) 🔁 · ${tail}`;
}

async function monitorText(env) {
  const [runRes, outPending, outFailed, drafts, queued, failed] = await Promise.all([
    sb(
      env,
      'hnbgu_monitor_runs?select=status,trigger_type,started_at,finished_at,pages_ok,pages_failed,notices_new,notices_updated,notifications_queued,notifications_sent,notifications_failed,errors_count,last_error,summary&order=started_at.desc&limit=1',
    ),
    sbCount(env, 'hnbgu_notification_outbox', '&status=eq.PENDING'),
    sbCount(env, 'hnbgu_notification_outbox', '&status=eq.FAILED'),
    sbCount(env, 'owner_study_drafts', '&state=in.(REVIEW,FAILED)'),
    sbCount(env, 'public_jobs', '&status=eq.queued'),
    sbCount(env, 'public_jobs', '&status=eq.failed'),
  ]);
  const run = runRes.ok && Array.isArray(runRes.data) ? runRes.data[0] : null;
  const lines = ['<b>Monitor</b>'];
  if (!run) {
    lines.push('• last run: none recorded');
  } else {
    lines.push(
      `• last run: <b>${esc(run.status || '?')}</b> (${esc(run.trigger_type || '?')}) · ${esc(fmtIst(run.finished_at || run.started_at))} IST`,
    );
    lines.push(`• pages: ${num(run.pages_ok ?? 0)} ok, ${num(run.pages_failed ?? 0)} failed`);
    lines.push(`• notices: ${num(run.notices_new ?? 0)} new, ${num(run.notices_updated ?? 0)} updated`);
    lines.push(
      `• push: ${num(run.notifications_queued ?? 0)} queued, ${num(run.notifications_sent ?? 0)} sent, ${num(run.notifications_failed ?? 0)} failed`,
    );
    if (Number(run.errors_count || 0) > 0) {
      lines.push(`• errors: ${num(run.errors_count)}${run.last_error ? ` — ${esc(clip(run.last_error, 140))}` : ''}`);
    }
    if (run.summary) lines.push(`<i>${esc(clip(run.summary, 260))}</i>`);
  }
  lines.push(`• outbox: ${num(outPending)} pending, ${num(outFailed)} failed`);
  lines.push(`• drafts waiting: ${num(drafts)}`);
  lines.push(`• app queue: ${num(queued)} pending, ${num(failed)} failed`);
  return lines.join('\n');
}

async function cronText(env) {
  const reportKey = env.SENTINEL_REPORT_KEY;
  const reportUrl = env.SENTINEL_REPORT_URL;
  if (!reportKey || !reportUrl) {
    return '⚠️ Sentinel report not configured (SENTINEL_REPORT_KEY / SENTINEL_REPORT_URL)';
  }
  try {
    const r = await fetch(reportUrl, {
      method: 'GET',
      headers: {
        'x-sentinel-key': reportKey,
        'accept': 'application/json',
      },
    });
    if (!r.ok) return `⚠️ Sentinel report unavailable (HTTP ${r.status})`;
    const body = await r.json().catch(() => null);
    if (!body || !body.brief) return '⚠️ Sentinel report unavailable';
    return body.brief;
  } catch {
    return '⚠️ Sentinel report unavailable';
  }
}

async function alertsText(env, args) {
  if (String(args[0] || '').toLowerCase() === 'read') {
    const res = await sb(env, 'owner_security_alerts?read_at=is.null', {
      method: 'PATCH',
      body: { read_at: Date.now() },
      prefer: 'return=representation',
    });
    if (!res.ok) return '⚠️ Could not update alerts';
    const n = Array.isArray(res.data) ? res.data.length : 0;
    return n === 0 ? 'No unread alerts ✅' : `Marked ${num(n)} alert(s) as read ✅`;
  }
  const [unread, total] = await Promise.all([
    sb(
      env,
      'owner_security_alerts?read_at=is.null&select=id,kind,title,detail,created_at&order=created_at.desc&limit=8',
    ),
    sbCount(env, 'owner_security_alerts', '&read_at=is.null'),
  ]);
  if (!unread.ok) return '⚠️ Could not load alerts';
  const rows = Array.isArray(unread.data) ? unread.data : [];
  if (!rows.length) return '<b>Alerts</b>\nNo unread alerts ✅';
  const lines = [`<b>Unread alerts</b> (${total == null ? rows.length : esc(total)})`];
  for (const a of rows) {
    const detail = a.detail ? `\n   ${esc(clip(a.detail, 140))}` : '';
    lines.push(
      `• <b>${esc(clip(a.title || a.kind || 'Alert', 80))}</b>${detail}\n   <i>${esc(a.kind || '')} · ${esc(fmtIst(a.created_at))} IST</i>`,
    );
  }
  if (total != null && total > rows.length) lines.push(`<i>…and ${esc(total - rows.length)} more</i>`);
  lines.push('Use <code>/alerts read</code> to mark all read.');
  return lines.join('\n');
}

// Uses the site's own cached /api/version (GitHub -> settings -> fallback).
async function versionText(origin) {
  try {
    const r = await fetch(`${origin}/api/version`, { headers: { accept: 'application/json' } });
    if (!r.ok) return '<b>Version:</b> unavailable';
    const d = await r.json().catch(() => null);
    if (!d || !d.version) return '<b>Version:</b> unavailable';
    const date = d.publishedAt ? `\n<i>${esc(String(d.publishedAt).slice(0, 10))}</i>` : '';
    return `<b>Latest:</b> ${esc(d.version)}${date}\n${esc(d.apkUrl || '')}`;
  } catch {
    return '<b>Version:</b> unavailable';
  }
}

async function fetchPendingRoles(env) {
  const res = await sb(
    env,
    'role_requests?status=eq.PENDING&select=id,email,requested_role,note,created_at&order=created_at.asc&limit=200',
  );
  return res.ok && Array.isArray(res.data) ? res.data : null;
}

async function fetchPendingReports(env) {
  const res = await sb(
    env,
    'content_reports?status=eq.PENDING&select=id,target_type,target_id,reason,created_at&order=created_at.asc&limit=200',
  );
  return res.ok && Array.isArray(res.data) ? res.data : null;
}

// Match a full id or a unique prefix (>= 4 chars) against pending rows.
function matchRef(rows, ref) {
  const r = String(ref || '')
    .trim()
    .toLowerCase()
    .replace(/^#/, '');
  if (r.length < 4) return { error: 'short' };
  const exact = rows.find((x) => String(x.id).toLowerCase() === r);
  if (exact) return { row: exact };
  const hits = rows.filter((x) => String(x.id).toLowerCase().startsWith(r));
  if (hits.length === 1) return { row: hits[0] };
  if (hits.length === 0) return { error: 'none' };
  return { error: 'ambiguous' };
}

async function pendingText(env) {
  const [roles, reports] = await Promise.all([fetchPendingRoles(env), fetchPendingReports(env)]);
  if (!roles && !reports) return '⚠️ Could not load pending queue';
  const rl = roles || [];
  const rep = reports || [];
  const lines = ['<b>Pending</b>', `• role requests: ${num(rl.length)}`, `• content reports: ${num(rep.length)}`];
  if (!rl.length && !rep.length) {
    lines.push('', 'Queue clear ✅');
    return lines.join('\n');
  }
  if (rl.length) {
    lines.push('', '<b>Role requests</b>');
    for (const r of rl.slice(0, 5)) {
      lines.push(
        `<code>${esc(shortId(r.id))}</code> · <b>${esc(r.requested_role || '?')}</b> · ${esc(clip(r.email || '(no email)', 48))}`,
      );
    }
    if (rl.length > 5) lines.push(`<i>…and ${esc(rl.length - 5)} more — /roles</i>`);
    lines.push('<i>/approve &lt;id&gt; · /reject &lt;id&gt;</i>');
  }
  if (rep.length) {
    lines.push('', '<b>Content reports</b>');
    for (const r of rep.slice(0, 5)) {
      lines.push(
        `<code>${esc(shortId(r.id))}</code> · <b>${esc(r.target_type || '?')}</b> · ${esc(clip(r.reason || 'no reason', 80))}`,
      );
    }
    if (rep.length > 5) lines.push(`<i>…and ${esc(rep.length - 5)} more — /reports</i>`);
    lines.push('<i>/dismiss &lt;id&gt; · /hide &lt;id&gt;</i>');
  }
  return lines.join('\n');
}

async function rolesText(env) {
  const rows = await fetchPendingRoles(env);
  if (!rows) return '⚠️ Could not load role requests';
  if (!rows.length) return '<b>Pending role requests:</b> none ✅';
  const lines = [`<b>Pending role requests</b> (${rows.length})`];
  for (const r of rows.slice(0, 10)) {
    lines.push(`<code>${esc(shortId(r.id))}</code> · <b>${esc(r.requested_role || '?')}</b> · ${esc(clip(r.email || '(no email)', 60))}`);
    const meta = [r.note ? clip(r.note, 100) : '', fmtIst(r.created_at) + ' IST'].filter(Boolean).join(' · ');
    lines.push(`   <i>${esc(meta)}</i>`);
  }
  if (rows.length > 10) lines.push(`<i>…and ${esc(rows.length - 10)} more</i>`);
  lines.push('<i>/approve &lt;id&gt; · /reject &lt;id&gt;</i>');
  return lines.join('\n');
}

async function decideRoleText(env, args, approve) {
  const verb = approve ? '/approve' : '/reject';
  const ref = args[0];
  if (!ref) return `Usage: <code>${verb} &lt;id&gt;</code> — see /roles`;
  const rows = await fetchPendingRoles(env);
  if (!rows) return '⚠️ Could not load role requests';
  const m = matchRef(rows, ref);
  if (m.error === 'short') return '⚠️ Use at least 4 characters of the request ID (see /roles)';
  if (m.error === 'ambiguous') return '⚠️ Multiple pending requests match — use more characters';
  if (m.error) {
    if (/^[0-9a-f-]{36}$/i.test(ref.trim())) {
      const one = await sb(
        env,
        `role_requests?id=eq.${encodeURIComponent(ref.trim())}&select=id,status,requested_role,email&limit=1`,
      );
      const row = one.ok && Array.isArray(one.data) ? one.data[0] : null;
      if (row) return `⚠️ Request for ${esc(clip(row.email || 'user', 48))} is already <b>${esc(row.status)}</b>`;
    }
    return `⚠️ No pending role request matches <code>${esc(clip(ref, 40))}</code>`;
  }
  const row = m.row;
  const out = await rpc(env, approve ? 'admin_approve_role_request' : 'admin_reject_role_request', {
    p_request: row.id,
  });
  if (!out) return '⚠️ Role update failed (RPC error)';
  if (out.ok === false) return `⚠️ ${esc(out.error || 'Role update failed')}`;
  const role = `<b>${esc(row.requested_role || '?')}</b>`;
  const email = esc(row.email || '(no email)');
  return approve
    ? `Approved ✅ ${email} → ${role}`
    : `Rejected ✅ ${email} (${role})\n<i>User keeps the current role.</i>`;
}

async function reportsText(env) {
  const rows = await fetchPendingReports(env);
  if (!rows) return '⚠️ Could not load reports';
  if (!rows.length) return '<b>Pending content reports:</b> none ✅';
  const lines = [`<b>Pending content reports</b> (${rows.length})`];
  for (const r of rows.slice(0, 10)) {
    lines.push(
      `<code>${esc(shortId(r.id))}</code> · <b>${esc(r.target_type || '?')}</b> · <code>${esc(clip(r.target_id, 16))}</code>`,
    );
    lines.push(`   <i>${esc(clip(r.reason || 'no reason', 120))} · ${esc(fmtIst(r.created_at))} IST</i>`);
  }
  if (rows.length > 10) lines.push(`<i>…and ${esc(rows.length - 10)} more</i>`);
  lines.push('<i>/dismiss &lt;id&gt; (report only) · /hide &lt;id&gt; (hide target)</i>');
  return lines.join('\n');
}

async function resolvePendingReport(env, ref) {
  const rows = await fetchPendingReports(env);
  if (!rows) return { error: '⚠️ Could not load reports' };
  const m = matchRef(rows, ref);
  if (m.error === 'short') return { error: '⚠️ Use at least 4 characters of the report ID (see /reports)' };
  if (m.error === 'ambiguous') return { error: '⚠️ Multiple reports match — use more characters' };
  if (m.error) return { error: `⚠️ No pending report matches <code>${esc(clip(ref, 40))}</code>` };
  return { row: m.row };
}

async function dismissReportText(env, args) {
  const ref = args[0];
  if (!ref) return 'Usage: <code>/dismiss &lt;id&gt;</code> — see /reports';
  const found = await resolvePendingReport(env, ref);
  if (found.error) return found.error;
  const row = found.row;
  const res = await sb(env, `content_reports?id=eq.${encodeURIComponent(row.id)}&status=eq.PENDING`, {
    method: 'PATCH',
    body: { status: 'DISMISSED', resolution: 'DISMISS', reviewed_by: 'telegram-bot', reviewed_at: Date.now() },
    prefer: 'return=representation',
  });
  if (!res.ok) return '⚠️ Could not update report';
  const n = Array.isArray(res.data) ? res.data.length : 0;
  return n
    ? `Dismissed ✅ <b>${esc(row.target_type)}</b> report <code>${esc(shortId(row.id))}</code>`
    : '⚠️ Report was already handled';
}

async function hideTargetText(env, args) {
  const ref = args[0];
  if (!ref) return 'Usage: <code>/hide &lt;id&gt;</code> — see /reports';
  const found = await resolvePendingReport(env, ref);
  if (found.error) return found.error;
  const row = found.row;
  const out = await rpc(env, 'admin_moderate_content', {
    p_target_type: row.target_type,
    p_target_id: row.target_id,
    p_action: 'HIDE',
  });
  if (!out) return '⚠️ Hide failed (RPC error)';
  if (out.ok === false) return `⚠️ ${esc(out.error || 'Hide failed')}`;
  return `Hidden ✅ <b>${esc(row.target_type)}</b> <code>${esc(clip(row.target_id, 16))}</code>\n<i>Pending reports for this target were resolved.</i>`;
}

async function reviewsText(env) {
  const [total, res] = await Promise.all([
    sbCount(env, 'public_app_reviews'),
    sb(
      env,
      'public_app_reviews?select=name,app_version,overall_rating,bugs,suggestions,what_worked,created_at&order=created_at.desc&limit=3',
    ),
  ]);
  if (!res.ok) return '⚠️ Could not load reviews';
  const rows = Array.isArray(res.data) ? res.data : [];
  if (!rows.length) return `<b>App reviews:</b> ${num(total ?? 0)} — none yet`;
  const lines = [`<b>App reviews</b> (total ${total == null ? rows.length : esc(total)})`];
  for (const r of rows) {
    const rating = Math.max(0, Math.min(5, Number(r.overall_rating) || 0));
    const stars = '★'.repeat(rating) + '☆'.repeat(5 - rating);
    lines.push(
      `\n${stars} <b>${rating}/5</b> · ${esc(clip(r.name || 'Anonymous', 40))}${r.app_version ? ` · ${esc(clip(r.app_version, 20))}` : ''}`,
    );
    lines.push(`<i>${esc(fmtIst(r.created_at))} IST</i>`);
    if (r.what_worked) lines.push(`✅ ${esc(clip(r.what_worked, 150))}`);
    if (r.bugs) lines.push(`🐞 ${esc(clip(r.bugs, 150))}`);
    if (r.suggestions) lines.push(`💡 ${esc(clip(r.suggestions, 150))}`);
  }
  return lines.join('\n');
}

async function pageviewsText(env) {
  const [a, b] = await Promise.all([hogql(env, pv24), hogql(env, pv7)]);
  if (!a && !b) return '⚠️ PostHog query failed';
  return `<b>Pageviews</b>\n• 24h: ${num(a && a[0] && a[0][0])}\n• 7d: ${num(b && b[0] && b[0][0])}`;
}

async function visitorsText(env) {
  const r = await hogql(
    env,
    "select count(distinct person_id) from events where event = '$pageview' and timestamp >= now() - interval 1 day",
  );
  if (!r) return '⚠️ PostHog query failed';
  return `<b>Unique visitors (24h):</b> ${num(r[0] && r[0][0])}`;
}

async function liveText(env) {
  const r = await hogql(
    env,
    "select count() from events where event = '$pageview' and timestamp >= now() - interval 5 minute",
  );
  if (!r) return '⚠️ PostHog query failed';
  return `<b>Pageviews (last 5 min):</b> ${num(r[0] && r[0][0])}`;
}

async function topText(env) {
  const r = await hogql(
    env,
    "select properties.$pathname as path, count() as c from events where event = '$pageview' and timestamp >= now() - interval 7 day group by path order by c desc limit 5",
  );
  if (!r) return '⚠️ PostHog query failed';
  if (!r.length) return '<b>Top pages (7d):</b> none';
  return '<b>Top pages (7d)</b>\n' + r.map(([p, c]) => `${num(c)}  <code>${esc(p || '/')}</code>`).join('\n');
}

async function countriesText(env) {
  const r = await hogql(
    env,
    "select properties.$geoip_country_name as c, count() as n from events where event = '$pageview' and timestamp >= now() - interval 7 day group by c order by n desc limit 5",
  );
  if (!r) return '⚠️ PostHog query failed';
  if (!r.length) return '<b>Countries (7d):</b> none';
  return '<b>Countries (7d)</b>\n' + r.map(([c, n]) => `${num(n)}  ${esc(c || 'Unknown')}`).join('\n');
}

async function sessionsText(env) {
  const r = await hogql(
    env,
    "select count(distinct properties.$session_id) from events where event = '$pageview' and timestamp >= now() - interval 7 day",
  );
  if (!r) return '⚠️ PostHog query failed';
  return `<b>Sessions (7d):</b> ${num(r[0] && r[0][0])}`;
}

async function todayText(env) {
  const [agg, top] = await Promise.all([
    hogql(
      env,
      "select count() as pv, count(distinct person_id) as uv from events where event = '$pageview' and timestamp >= now() - interval 1 day",
    ),
    hogql(
      env,
      "select properties.$pathname as p, count() as c from events where event = '$pageview' and timestamp >= now() - interval 1 day group by p order by c desc limit 1",
    ),
  ]);
  if (!agg) return '⚠️ PostHog query failed';
  const pv = agg[0] && agg[0][0];
  const uv = agg[0] && agg[0][1];
  const line = top && top[0] ? `\n• top page: <code>${esc(top[0][0] || '/')}</code> (${num(top[0][1])})` : '';
  return `<b>Last 24h</b>\n• pageviews: ${num(pv)}\n• visitors: ${num(uv)}${line}`;
}

async function controlText(env, paused) {
  const r = await rpc(env, 'service_set_monitor_paused', { p_paused: paused });
  if (!r) return '⚠️ Monitor update failed';
  if (r.changed) return paused ? 'Monitor paused ⏸ ✅' : 'Monitor resumed ▶️ ✅';
  return paused ? 'Monitor already paused ⏸' : 'Monitor already running ▶️';
}

export async function onRequestPost(context) {
  const { request, env } = context;
  const secret = env.TELEGRAM_WEBHOOK_SECRET;
  // Fail closed: never accept updates when the secret is missing or wrong.
  if (!secret || request.headers.get('x-telegram-bot-api-secret-token') !== secret) {
    return new Response('forbidden', { status: 403 });
  }
  if (!env.TELEGRAM_CHAT_ID) return ok();
  let update;
  try {
    update = await request.json();
  } catch {
    return ok();
  }
  // Only fresh messages: edits are ignored so a corrected command runs once.
  const msg = update && update.message;
  if (!msg || typeof msg.text !== 'string') return ok();
  if (String(msg.chat && msg.chat.id) !== String(env.TELEGRAM_CHAT_ID)) return ok();

  const origin = new URL(request.url).origin;
  const raw = msg.text.trim();
  const parts = raw.split(/\s+/);
  const cmd = parts[0].toLowerCase().replace(/@[a-z0-9_]+$/, '');
  const args = parts.slice(1);
  let reply;
  try {
    switch (cmd) {
      case '/start':
      case '/help':
        reply = HELP;
        break;
      case '/status':
        reply = await statusText(env, origin);
        break;
      case '/stats':
        reply = await statsText(env);
        break;
      case '/queue':
        reply = await queueText(env);
        break;
      case '/retry':
        reply = await retryText(env, origin);
        break;
      case '/monitor':
        reply = await monitorText(env);
        break;
      case '/cron':
        reply = await cronText(env);
        break;
      case '/alerts':
        reply = await alertsText(env, args);
        break;
      case '/version':
        reply = await versionText(origin);
        break;
      case '/pending':
        reply = await pendingText(env);
        break;
      case '/roles':
        reply = await rolesText(env);
        break;
      case '/approve':
        reply = await decideRoleText(env, args, true);
        break;
      case '/reject':
        reply = await decideRoleText(env, args, false);
        break;
      case '/reports':
        reply = await reportsText(env);
        break;
      case '/dismiss':
        reply = await dismissReportText(env, args);
        break;
      case '/hide':
        reply = await hideTargetText(env, args);
        break;
      case '/reviews':
        reply = await reviewsText(env);
        break;
      case '/today':
        reply = await todayText(env);
        break;
      case '/pageviews':
        reply = await pageviewsText(env);
        break;
      case '/visitors':
        reply = await visitorsText(env);
        break;
      case '/top':
        reply = await topText(env);
        break;
      case '/countries':
        reply = await countriesText(env);
        break;
      case '/sessions':
        reply = await sessionsText(env);
        break;
      case '/live':
        reply = await liveText(env);
        break;
      case '/pause':
        reply = await controlText(env, true);
        break;
      case '/resume':
        reply = await controlText(env, false);
        break;
      default:
        reply = 'Unknown command. /help';
    }
  } catch {
    reply = '⚠️ Command failed';
  }
  await tgSendHtml(env, reply);
  return ok();
}

export async function onRequest(context) {
  if (context.request.method !== 'POST') return ok();
  return onRequestPost(context);
}
