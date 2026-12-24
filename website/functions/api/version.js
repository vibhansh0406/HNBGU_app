// GET /api/version — proxies GitHub latest release to avoid CORS from browser.
// Auto-evolve: when a new GitHub release is published, website download links and version badges update automatically.
// Falls back to hardcoded version if GitHub API is unavailable (rate-limited on shared IPs).
const FALLBACK_VERSION = 'v1.3.0';
const FALLBACK_APK_URL = 'https://github.com/vibhansh0406/HNBGU_app/releases/latest';

export async function onRequest() {
  try {
    const res = await fetch(
      'https://api.github.com/repos/vibhansh0406/HNBGU_app/releases/latest',
      { headers: { Accept: 'application/vnd.github+json', 'User-Agent': 'CampusOne-Website' } },
    );
    if (res.ok) {
      const data = await res.json();
      const apk = Array.isArray(data.assets)
        ? data.assets.find((a) => typeof a?.name === 'string' && a.name.toLowerCase().endsWith('.apk'))
        : null;
      return new Response(
        JSON.stringify({
          status: 'success',
          version: data.tag_name || FALLBACK_VERSION,
          apkUrl: (apk && apk.browser_download_url) || FALLBACK_APK_URL,
          publishedAt: data.published_at || '',
        }),
        { headers: { 'Content-Type': 'application/json', 'Cache-Control': 'public, max-age=3600' } },
      );
    }
  } catch {
    // GitHub API unavailable — fall through to fallback
  }
  // Fallback: return last known version
  return new Response(
    JSON.stringify({
      status: 'success',
      version: FALLBACK_VERSION,
      apkUrl: FALLBACK_APK_URL,
      publishedAt: '',
      source: 'fallback',
    }),
    { headers: { 'Content-Type': 'application/json', 'Cache-Control': 'public, max-age=3600' } },
  );
}
