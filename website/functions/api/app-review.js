// POST /api/app-review — app reviews.
// Contract mirrors the previous Vercel handler (forms.js): honeypot field
// `website`, `formStartedAt` timing gate, duplicate email -> 409.
import { guard, invalid, duplicate, failed, json, s, arr, EMAIL_RE, findBy, insertRow } from '../_lib/formkit.js';
import { enqueue, queueEnabled } from '../_lib/queue.js';

export async function onRequestPost(context) {
  const g = await guard(context.request, context.env);
  if (g.error) return g.error;
  const b = g.body;

  const name = s(b.name, 80);
  const email = s(b.email, 254).toLowerCase();
  const rating = Number(b.overallRating);
  const useAfterLaunch = s(b.useAfterLaunch, 80);
  if (!name || !EMAIL_RE.test(email) || !Number.isInteger(rating) || rating < 1 || rating > 5 || !useAfterLaunch) {
    return invalid();
  }

  const existing = await findBy(context.env, 'public_app_reviews', 'email', email);
  if (existing) return duplicate('A review already exists for this email.');

  const ip = context.request.headers.get('cf-connecting-ip') || '';
  const ua = context.request.headers.get('user-agent') || '';

  const row = {
    name,
    email,
    app_version: s(b.appVersion, 32),
    device_model: s(b.deviceModel, 120),
    overall_rating: rating,
    sections_tested: arr(b.sectionsTested, 20, 80),
    bugs: s(b.bugs, 4000),
    suggestions: s(b.suggestions, 4000),
    what_worked: s(b.whatWorked, 2000),
    use_after_launch: useAfterLaunch,
    ip_address: ip,
    user_agent: ua,
  };
  const inserted = await insertRow(context.env, 'public_app_reviews', row);
  if (inserted.duplicate) return duplicate('A review already exists for this email.');
  if (!inserted.ok) return failed();
  if (queueEnabled(context.env) && context.waitUntil) {
    context.waitUntil(enqueue(context.env, 'app_review_notify', { name, email, rating }));
  }
  return json({ status: 'success' });
}

export async function onRequest(context) {
  if (context.request.method !== 'POST') {
    return json({ status: 'error', message: 'Invalid form submission. Please try again.' }, 405);
  }
  return onRequestPost(context);
}
