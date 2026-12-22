// GET /status/api/status — proxy to the existing live monitoring Worker
// (campusone-status). The worker stays the source of truth; this route only
// re-exposes its public JSON on the Pages domain with short cache headers.
const UPSTREAM = 'https://campusone-status.vvibhansh.workers.dev/api/status';

export async function onRequestGet() {
  try {
    const upstream = await fetch(UPSTREAM, { headers: { accept: 'application/json' } });
    const body = await upstream.text();
    return new Response(body, {
      status: upstream.status,
      headers: {
        'content-type': 'application/json',
        'cache-control': 'public, max-age=30',
      },
    });
  } catch {
    return new Response(JSON.stringify({ database: 'unreachable', cache: 'unreachable', api: 'unreachable' }), {
      status: 502,
      headers: { 'content-type': 'application/json', 'cache-control': 'no-store' },
    });
  }
}
