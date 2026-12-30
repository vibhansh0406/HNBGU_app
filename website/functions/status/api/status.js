// Legacy /status/api/status path redirects to /api/status.
import { redirectTo } from '../../_lib/routes.js';

export function onRequest(context) {
  return redirectTo(context.request, '/api/status');
}
