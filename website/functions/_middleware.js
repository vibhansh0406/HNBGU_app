import { canonicalPath, redirectTo } from './_lib/routes.js';

export async function onRequest(context) {
  const url = new URL(context.request.url);
  const canonical = canonicalPath(url.pathname);
  if (canonical !== url.pathname) return redirectTo(context.request, canonical);
  return context.next();
}
