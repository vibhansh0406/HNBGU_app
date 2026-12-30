const LEGACY_PATHS = {
  '/ph': '/api/ph',
  '/status/api/status': '/api/status',
};

export function canonicalPath(pathname) {
  let path = pathname;
  if (path.length > 1 && path.endsWith('/')) path = path.slice(0, -1);
  return LEGACY_PATHS[path] || path;
}

export function redirectTo(request, pathname) {
  const url = new URL(request.url);
  url.pathname = pathname;
  return Response.redirect(url.toString(), 308);
}
