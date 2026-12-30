// Legacy /ph path redirects to /api/ph.
import { redirectTo } from './_lib/routes.js';

export function onRequest(context) {
  return redirectTo(context.request, '/api/ph');
}
