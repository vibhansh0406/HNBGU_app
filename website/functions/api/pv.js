// POST /api/pv — real-time pageview notification to the owner's Telegram.
// Throttled: per-IP 30/min and per path+IP 20s dedupe (via Redis) so reloads
// and spam don't flood the chat.
import { tgSendHtml, esc } from '../_lib/telegram.js';
import { redis, redisPipeline, redisConfigured } from '../_lib/redis.js';

const ok = () => new Response('ok');

const clean = (v, max) =>
  String(v == null ? '' : v)
    .replace(/[\u0000-\u001f\u007f]/g, ' ')
    .trim()
    .slice(0, max);

const int = (v) => {
  const n = Number(v);
  return Number.isFinite(n) && n > 0 && n < 10000 ? Math.round(n) : 0;
};

const num = (v, max) => {
  const n = Number(v);
  return Number.isFinite(n) && n > 0 && n <= max ? Math.round(n * 10) / 10 : 0;
};

const flag = (cc) =>
  /^[A-Z]{2}$/.test(cc) ? String.fromCodePoint(...[...cc].map((c) => 0x1f1a5 + c.charCodeAt(0))) : '';

const escAttr = (s) => esc(s).replace(/"/g, '&quot;');
const SELF_HOST = 'campusonehnbgu.pages.dev';

const cw = (s) => {
  let w = 0;
  for (const ch of String(s)) {
    const cp = ch.codePointAt(0);
    if (cp === 0xfe0f || cp === 0x200d) continue;
    w += (cp >= 0x2190 && cp <= 0x27bf) || cp >= 0x1f000 ? 2 : 1;
  }
  return w;
};

const clip = (s, max) => {
  const t = String(s);
  if (t.length <= max) return t;
  const cut = t.slice(0, max - 1);
  const sp = cut.lastIndexOf(' ');
  return `${(sp >= max - 12 ? cut.slice(0, sp) : cut).trimEnd()}…`;
};

const pack = (icon, parts, max = 32) => {
  const sep = ' · ';
  const cont = '  ';
  const lines = [];
  let cur = `${icon} `;
  let curW = cw(icon) + 1;
  let has = false;
  for (const p of parts) {
    if (!p) continue;
    const pw = cw(p);
    if (has && curW + sep.length + pw > max) {
      lines.push(cur);
      cur = cont;
      curW = cw(cont);
      has = false;
    }
    cur += (has ? sep : '') + p;
    curW += (has ? sep.length : 0) + pw;
    has = true;
  }
  if (has) lines.push(cur);
  return lines;
};

function sourceLine(ref) {
  if (!ref) return '';
  try {
    const u = new URL(ref);
    if (u.protocol !== 'http:' && u.protocol !== 'https:') return `↩️ from ${esc(clip(ref, 24))}`;
    if (u.hostname === SELF_HOST) {
      const p = `${u.pathname}${u.search}` || '/';
      return `↩️ from <code>${esc(clip(p, 24))}</code>`;
    }
    const host = u.hostname.replace(/^www\./, '');
    const label = clip(`${host}${u.pathname && u.pathname !== '/' ? u.pathname : ''}`, 24);
    return `↩️ from <a href="${escAttr(ref)}">${esc(label)}</a>`;
  } catch {
    return `↩️ from ${esc(clip(ref, 24))}`;
  }
}

const MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];

const istDate = (ts) => {
  const d = new Date(ts + 19800000);
  return `${d.getUTCDate()} ${MONTHS[d.getUTCMonth()]} ${d.getUTCFullYear()}`;
};

function parseDevice(ua, headers, chModel, pver) {
  const s = clean(ua, 500);
  const platform = clean(headers.get('sec-ch-ua-platform'), 30).replace(/"/g, '');
  const mobile = headers.get('sec-ch-ua-mobile') === '?1' || /Mobi|Android|iPhone|iPad|iPod|Windows Phone/i.test(s);
  const reduced = /Android 10;\s*K\b/i.test(s);
  const pvNum = clean(pver, 16) || clean(headers.get('sec-ch-ua-platform-version'), 16);
  const pvMajor = pvNum ? (pvNum.split('.')[0].replace(/[^\d]/g, '') || '') : '';
  let os = '';
  let m;
  if (/Android/i.test(s) || /Android/i.test(platform)) {
    const uaVer = reduced ? '' : (s.match(/Android\s*([\d.]+)/i) || [])[1] || '';
    const v = pvMajor || uaVer;
    os = v ? `Android ${v}` : 'Android';
  } else if ((m = s.match(/(?:iPhone|iPad|iPod).*?OS ([\d_]+)/i))) os = `iOS ${m[1].replace(/_/g, '.')}`;
  else if (/iPhone|iPad|iPod/i.test(s)) os = 'iOS';
  else if (/Windows NT 10\.0/i.test(s)) os = 'Windows 10/11';
  else if ((m = s.match(/Windows NT ([\d.]+)/i))) os = `Windows ${m[1]}`;
  else if ((m = s.match(/Mac OS X ([\d_]+)/i))) os = `macOS ${m[1].replace(/_/g, '.')}`;
  else if (/CrOS/i.test(s)) os = 'ChromeOS';
  else if (/Linux/i.test(s)) os = 'Linux';
  if (!os && platform) os = platform;
  if (!os) os = 'Unknown OS';

  let browser = '';
  if ((m = s.match(/(?:Edg|EdgA|EdgiOS)\/([\d.]+)/i))) browser = `Edge ${m[1].split('.')[0]}`;
  else if ((m = s.match(/OPR\/([\d.]+)/i))) browser = `Opera ${m[1].split('.')[0]}`;
  else if ((m = s.match(/SamsungBrowser\/([\d.]+)/i))) browser = `Samsung Internet ${m[1].split('.')[0]}`;
  else if ((m = s.match(/(?:CriOS|Chrome)\/([\d.]+)/i))) browser = `Chrome ${m[1].split('.')[0]}`;
  else if ((m = s.match(/(?:FxiOS|Firefox)\/([\d.]+)/i))) browser = `Firefox ${m[1].split('.')[0]}`;
  else if ((m = s.match(/Version\/([\d.]+).*Safari/i))) browser = `Safari ${m[1].split('.')[0]}`;
  else if (/Safari\//i.test(s)) browser = 'Safari';
  else if (/curl\//i.test(s)) browser = 'curl';
  else if (/bot|crawler|spider/i.test(s)) browser = 'Bot';

  const bodyModel = clean(chModel, 40).replace(/"/g, '').trim();
  const hdrModel = clean(headers.get('sec-ch-ua-model'), 40).replace(/"/g, '').trim();
  let model = '';
  for (const cand of [bodyModel, hdrModel]) {
    if (cand && !/^(K|wv|Mobile|Linux|U)$/i.test(cand)) {
      model = cand;
      break;
    }
  }
  if (!model && !reduced) {
    const mm = s.match(/Android\s[\d.]+;\s*([^;)]+)\)/i);
    if (mm) {
      const cand = mm[1].replace(/\s+Build.*$/i, '').trim();
      if (cand && !/^(K|wv|Mobile|Linux|U)$/i.test(cand)) model = clean(cand, 40);
    }
  }
  let app = '';
  if (/Instagram/i.test(s)) app = 'Instagram';
  else if (/FBAN|FBAV|FB_IAB|FB4A/i.test(s)) app = 'Facebook';
  else if (/WhatsApp/i.test(s)) app = 'WhatsApp';
  else if (/Snapchat/i.test(s)) app = 'Snapchat';
  else if (/LinkedInApp/i.test(s)) app = 'LinkedIn';
  else if (/Telegram/i.test(s)) app = 'Telegram';
  else if (/\bGSA\//i.test(s)) app = 'Google app';
  return { icon: mobile ? '📱' : '💻', name: model, os, browser, app: app ? `${app} app` : '' };
}

export async function onRequestPost(context) {
  const { request, env } = context;
  const origin = request.headers.get('origin') || '';
  const referer = request.headers.get('referer') || '';
  const sameSite = (h) => {
    try {
      const u = new URL(h);
      if (u.protocol === 'http:' && (u.hostname === 'localhost' || u.hostname === '127.0.0.1')) return true;
      return u.protocol === 'https:' && u.hostname === 'campusonehnbgu.pages.dev' && u.port === '';
    } catch {
      return false;
    }
  };
  // Browser page loads send Origin and/or Referer; missing or foreign headers are ignored.
  if (!origin && !referer) return ok();
  if (origin && !sameSite(origin)) return ok();
  if (referer && !sameSite(referer)) return ok();

  let body = {};
  try {
    body = await request.json();
  } catch {
    /* ignore */
  }
  let path = clean(body.path, 200) || '/';
  if (!path.startsWith('/')) path = `/${path}`;
  const ref = clean(body.ref, 300);
  const ip = clean(request.headers.get('cf-connecting-ip') || request.headers.get('x-forwarded-for'), 64) || 'unknown';
  const cf = request.cf || {};
  const country = clean(cf.country || request.headers.get('cf-ipcountry'), 8);
  const city = clean(cf.city || request.headers.get('cf-ipcity'), 60);
  const region = clean(cf.region || request.headers.get('cf-region'), 60);

  if (redisConfigured(env)) {
    const window = Math.floor(Date.now() / 60000);
    const ipKey = `pvrl:${ip}:${window}`;
    const out = await redisPipeline(env, [['INCR', ipKey], ['EXPIRE', ipKey, 70]]);
    if (out && typeof out[0] === 'number' && out[0] > 30) return ok();
    const seen = await redis(env, 'SET', `pv:${path}:${ip}`, '1', 'EX', '20', 'NX');
    if (seen !== 'OK') return ok();
  }

  let vCount = 0, vFirst = '';
  if (redisConfigured(env)) {
    try {
      const out = await redisPipeline(env, [
        ['INCR', `pvv:${ip}`],
        ['EXPIRE', `pvv:${ip}`, 2592000],
        ['SET', `pvf:${ip}`, String(Date.now()), 'EX', '31536000', 'NX'],
        ['GET', `pvf:${ip}`],
      ]);
      if (out && typeof out[0] === 'number') {
        vCount = out[0];
        const first = Number(out[3]);
        vFirst = Number.isFinite(first) && first > 0 ? istDate(first) : '';
      }
    } catch {
      /* non-fatal */
    }
  }

  const place = [city && city !== region ? city : '', region].filter(Boolean).join(', ');
  const postal = clean(cf.postalCode, 12);
  const lat = cf.latitude != null && cf.latitude !== '' ? Number(cf.latitude) : NaN;
  const lon = cf.longitude != null && cf.longitude !== '' ? Number(cf.longitude) : NaN;
  const coords = Number.isFinite(lat) && Number.isFinite(lon) ? `${lat.toFixed(2)}, ${lon.toFixed(2)}` : '';
  const sw = int(body.sw), sh = int(body.sh), vw = int(body.vw), vh = int(body.vh);
  const dpr = (() => {
    const n = Number(body.dpr);
    return Number.isFinite(n) && n > 0 && n <= 10 ? Math.round(n * 100) / 100 : 0;
  })();
  const touch = body.touch === true || body.touch === 1 || body.touch === '1';
  const physW = sw && dpr ? Math.round(sw * dpr) : 0, physH = sh && dpr ? Math.round(sh * dpr) : 0;
  let screen = '';
  if (physW && physH) screen = `${dpr !== 1 ? '≈' : ''}${physW}×${physH}`;
  else if (sw && sh) screen = `${sw}×${sh}`;
  else if (vw && vh) screen = `${vw}×${vh}`;
  if (screen) screen = [screen, dpr ? `@${dpr}x` : '', touch ? 'touch' : ''].filter(Boolean).join(' · ');
  const cores = int(body.cores), mem = int(body.mem);
  const hw = [cores ? `${cores} cores` : '', mem ? (mem >= 8 ? '8+ GB RAM' : `~${mem} GB RAM`) : ''].filter(Boolean).join(' · ');
  const netRaw = clean(body.net, 12);
  const netType = { 'slow-2g': '2G', '2g': '2G', '3g': '3G', '4g': '4G' }[netRaw.toLowerCase()] || netRaw;
  const down = num(body.down, 1000);
  const rtt = int(body.rtt);
  const save = body.save === true || body.save === 1 || body.save === '1';
  const net = [netType, down ? `${down} Mbps` : '', rtt ? `${rtt} ms` : '', save ? 'save-data' : ''].filter(Boolean).join(' · ');
  const lang = clean(body.lang, 24) || clean((request.headers.get('accept-language') || '').split(',')[0], 24);
  const langs = clean(body.langs, 80);
  const tz = clean(body.tz, 40) || clean(cf.timezone, 40);
  const slr = clean(body.sl, 8);
  const siteLang = slr === 'hi' ? 'Hindi' : slr === 'en' ? 'English' : '';
  const asn = clean(cf.asn, 12);
  const org = clean(cf.asOrganization, 60);
  const tls = clean(cf.tlsVersion, 12);
  const edge = [
    clean(cf.colo, 8),
    clean(cf.httpProtocol, 12),
    tls ? (/^tls/i.test(tls) ? tls : `TLS ${tls}`) : '',
  ].filter(Boolean).join(' · ');
  const bm = cf.botManagement || {};
  const bot = [typeof bm.score === 'number' ? `score ${bm.score}` : '', bm.verifiedBot ? 'verified' : ''].filter(Boolean).join(' · ');
  const bat = Math.min(int(body.bat), 100);
  const chr = body.chr === true || body.chr === 1 || body.chr === '1';
  const dv = int(body.dv);
  const camp = [];
  const qi = path.indexOf('?');
  if (qi >= 0) {
    const qs = new URLSearchParams(path.slice(qi + 1));
    for (const k of ['utm_source', 'utm_medium', 'utm_campaign', 'utm_content', 'utm_term']) {
      const v = qs.get(k);
      if (v) camp.push(`${k.slice(4)}=${clean(v, 40)}`);
    }
    for (const k of ['gclid', 'fbclid', 'igshid']) if (qs.get(k)) camp.push(k);
  }
  const showPath = camp.length && qi >= 0 ? path.slice(0, qi) || '/' : path;

  const dev = parseDevice(request.headers.get('user-agent'), request.headers, body.model, body.pv);
  const sec1 = [];
  const devHead = dev.name || dev.os;
  const devRest = dev.name && dev.os ? dev.os : '';
  const devTail = [dev.browser, dev.app].filter(Boolean);
  const devOne = [devHead, devRest, ...devTail].filter(Boolean);
  const devOneW = cw(dev.icon) + 1 + devOne.reduce((a, p, i) => a + cw(p) + (i ? 3 : 0), 0);
  if (devOneW <= 32) {
    const [first, ...rest] = devOne;
    sec1.push(`${dev.icon} <b>${esc(first)}</b>${rest.length ? ` · ${esc(rest.join(' · '))}` : ''}`);
  } else {
    sec1.push(`${dev.icon} <b>${esc(devHead)}</b>${devRest ? ` · ${esc(devRest)}` : ''}`);
    if (devTail.length) sec1.push(esc(devTail.join(' · ')));
  }
  if (screen) sec1.push(`📐 ${esc(screen)}`);
  if (hw) sec1.push(`⚙️ ${esc(hw)}`);
  if (net) sec1.push(`📶 ${esc(net)}`);
  if (bat) sec1.push(`🔋 ${bat}%${chr ? ' · charging' : ''}`);
  const loc1 = [lang, langs && langs !== lang ? langs : ''].filter(Boolean).join(' · ');
  if (loc1) sec1.push(`💬 ${esc(loc1)}`);
  const loc2 = [tz, siteLang ? `site ${siteLang}` : ''].filter(Boolean).join(' · ');
  if (loc2) sec1.push(`🕒 ${esc(loc2)}`);

  const sec2 = [];
  const cc = [flag(country), country].filter(Boolean).join(' ');
  const g1 = [cc, postal].filter(Boolean).join(' · ');
  if (g1) {
    sec2.push(`📍 ${esc(g1)}`);
    if (place) sec2.push(esc(clip(place, 32)));
  } else if (place) {
    sec2.push(`📍 ${esc(clip(place, 30))}`);
  }
  if (coords) sec2.push(`🧭 ${esc(coords)} (approx)`);
  if (ip !== 'unknown') sec2.push(`🌐 IP <code>${esc(ip)}</code>`);
  if (org && asn) {
    sec2.push(`🏢 AS${esc(asn)}`);
    sec2.push(esc(clip(org, 32)));
  } else if (org || asn) {
    sec2.push(`🏢 ${esc(org ? clip(org, 29) : `AS${asn}`)}`);
  }
  if (edge) sec2.push(`☁️ ${esc(edge)}`);

  const sec3 = [];
  if (camp.length) sec3.push(...pack('📣', camp).map(esc));
  if (dv) sec3.push(`🔁 Visit #${dv} on this device`);
  if (vCount) {
    const ipLine = `IP #${vCount}${vFirst ? ` · first ${vFirst}` : ''}`;
    sec3.push(`${dv ? '  ' : '🔁 '}${esc(ipLine)}`);
  }
  if (bot) sec3.push(`🤖 ${esc(`Bot ${bot}`)}`);
  const src = sourceLine(ref);
  if (src) sec3.push(src);

  const blocks = [`👀 <b>Pageview</b>\n<code>${esc(showPath)}</code>`];
  if (sec1.length) blocks.push(sec1.join('\n'));
  if (sec2.length) blocks.push(sec2.join('\n'));
  if (sec3.length) blocks.push(sec3.join('\n'));
  await tgSendHtml(env, blocks.join('\n\n'));
  return ok();
}

export async function onRequest(context) {
  if (context.request.method !== 'POST') return ok();
  return onRequestPost(context);
}
