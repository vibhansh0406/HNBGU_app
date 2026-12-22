// GET /api/submissions — all early-access applications + app reviews.
// Used by the submissions review page so the core team can shortlist applicants.
import { json, s } from '../_lib/formkit.js';

async function fetchAll(env, table) {
  const res = await fetch(
    `${String(env.SUPABASE_URL || '').replace(/\/$/, '')}/rest/v1/${table}?select=*&order=created_at.desc`,
    {
      headers: {
        apikey: env.SUPABASE_SERVICE_ROLE_KEY,
        Authorization: `Bearer ${env.SUPABASE_SERVICE_ROLE_KEY}`,
      },
    },
  );
  if (!res.ok) return [];
  return (await res.json().catch(() => [])) || [];
}

export async function onRequest(context) {
  if (context.request.method !== 'GET') {
    return json({ status: 'error', message: 'Invalid request.' }, 405);
  }
  if (!context.env.SUPABASE_URL || !context.env.SUPABASE_SERVICE_ROLE_KEY) {
    return json({ status: 'error', message: 'Server not configured.' }, 500);
  }

  const [joins, reviews] = await Promise.all([
    fetchAll(context.env, 'public_early_access_submissions'),
    fetchAll(context.env, 'public_app_reviews'),
  ]);

  const normalized = [
    ...joins.map((r) => ({
      type: 'early_access',
      name: s(r.name, 80),
      contact: s(r.contact, 254),
      email: '',
      ip: s(r.ip_address, 64),
      device: s(r.user_agent, 200),
      course: s(r.course, 80),
      year: s(r.year, 40),
      interest: s(r.interest, 80),
      rating: '',
      sections: '',
      feedback: s(r.note, 4000),
      created_at: r.created_at,
    })),
    ...reviews.map((r) => ({
      type: 'app_review',
      name: s(r.name, 80),
      contact: '',
      email: s(r.email, 254),
      ip: s(r.ip_address, 64),
      device: s(r.device_model, 120),
      course: '',
      year: '',
      interest: s(r.use_after_launch, 80),
      rating: r.overall_rating ?? '',
      sections: s(r.sections_tested?.join?.(', ') ?? '', 200),
      feedback: `${s(r.what_worked, 1000)} | ${s(r.bugs, 1000)} | ${s(r.suggestions, 1000)}`,
      created_at: r.created_at,
    })),
  ];

  normalized.sort((a, b) => (b.created_at || '').localeCompare(a.created_at || ''));

  return json({ count: normalized.length, submissions: normalized });
}
