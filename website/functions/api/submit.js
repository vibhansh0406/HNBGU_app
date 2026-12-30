// POST /api/submit — early-access applications.
// Contract mirrors the previous Vercel handler (forms.js): honeypot field
// `website`, `formStartedAt` timing gate, duplicate contact -> 409.
import { guard, invalid, duplicate, failed, json, s, arr, normalizeContact, findBy, insertRow } from '../_lib/formkit.js';
import { enqueue, queueEnabled } from '../_lib/queue.js';

export async function onRequestPost(context) {
  const g = await guard(context.request, context.env);
  if (g.error) return g.error;
  const b = g.body;

  const name = s(b.name, 80);
  const course = s(b.course, 80);
  const year = s(b.year, 40);
  const interest = s(b.interest, 80);
  const contact = normalizeContact(b.contact);
  if (!name || !course || !year || !interest || !contact) return invalid();

  const existing = await findBy(context.env, 'public_early_access_submissions', 'contact', contact);
  if (existing) return duplicate('This email or phone number has already been used.');

  const ip = context.request.headers.get('cf-connecting-ip') || '';
  const ua = context.request.headers.get('user-agent') || '';

  const row = {
    name,
    course,
    year,
    interest,
    problems: arr(b.problems, 20, 80),
    contributions: arr(b.contributions, 20, 80),
    availability: s(b.availability, 80),
    note: s(b.note, 2000),
    contact,
    ip_address: ip,
    user_agent: ua,
  };
  const inserted = await insertRow(context.env, 'public_early_access_submissions', row);
  if (inserted.duplicate) return duplicate('This email or phone number has already been used.');
  if (!inserted.ok) return failed();
  if (queueEnabled(context.env) && context.waitUntil) {
    context.waitUntil(enqueue(context.env, 'early_access_notify', { name, course, contact }));
  }
  return json({ status: 'success' });
}

export async function onRequest(context) {
  if (context.request.method !== 'POST') {
    return json({ status: 'error', message: 'Invalid form submission. Please try again.' }, 405);
  }
  return onRequestPost(context);
}
