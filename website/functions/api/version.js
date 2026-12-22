// GET /api/version — proxies GitHub latest release to avoid CORS from browser.
// Auto-evolve: when a new GitHub release is published, website download links and version badges update automatically.
export async function onRequest() {
  try {
    const res = await fetch(
      'https://api.github.com/repos/vibhansh0406/HNBGU_app/releases/latest',
      { headers: { Accept: 'application/vnd.github+json', 'User-Agent': 'CampusOne-Website' } },
    );
    if (!res.ok) {
      return new Response(JSON.stringify({ status: 'error', message: `GitHub API ${res.status}` }), { status: 502, headers: { 'Content-Type': 'application/json' } });
    }
    const data = await res.json();
    return new Response(
      JSON.stringify({
        status: 'success',
        version: data.tag_name || '',
        apkUrl: (data.assets && data.assets[0] && data.assets[0].browser_download_url) || '',
        publishedAt: data.published_at || '',
      }),
      { headers: { 'Content-Type': 'application/json', 'Cache-Control': 'public, max-age=3600' } },
    );
  } catch (error) {
    return new Response(JSON.stringify({ status: 'error', message: String(error && error.message ? error.message : error) }), { status: 502, headers: { 'Content-Type': 'application/json' } });
  }
}
