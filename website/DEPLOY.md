# CampusOne website — Cloudflare Pages deployment

Production: https://campusonehnbgu.pages.dev (Pages project `campusonehnbgu`).
Deploy root is this `website/` folder. CI (`.github/workflows/deploy-web.yml`)
deploys on every push to `main` touching `website/**`, after setting the
Pages secrets `SUPABASE_URL` and `SUPABASE_SERVICE_ROLE_KEY` from repo secrets.

Manual deploy:

```bash
npx wrangler@4 pages deploy website --project-name campusonehnbgu --branch main
```

## Routes

- `/` main website (index.html)
- `/form` forms hub (form.html)
- `/early-access` early-access application (early-access.html, POST /api/submit)
- `/app-review` app review (app-review.html, POST /api/app-review)
- `/status` status page (status.html + status.js, data via /api/status
  proxying the existing campusone-status Worker)
- `/submitted` submission receipt (submitted.html)
- `/privacy` privacy policy (privacy.html + legal.css)
- `/terms` terms of service (terms.html + legal.css)
- `/cookies` cookie and analytics policy (cookies.html + legal.css)
- `/disclaimer` disclaimer (disclaimer.html + legal.css)
- `/grievance` grievance and data requests (grievance.html + legal.css)

Public endpoints use the `/api/*` names without a trailing slash:
`/api/submit`, `/api/app-review`, `/api/version`, `/api/health`,
`/api/status`, `/api/ph` (PostHog loader + first-party beacon), and
`/api/pv` (beacon receiver). `functions/_middleware.js` redirects
trailing-slash variants with 308 and maps legacy `/ph` and
`/status/api/status` paths to `/api/ph` and `/api/status`.

Pages Functions live in `functions/`:
`api/submit.js`, `api/app-review.js` (shared logic in `_lib/formkit.js`,
writes to `public_early_access_submissions` / `public_app_reviews` with the
service-role key; RLS enabled with no public policies),
`api/status.js` (proxy to the status Worker), `api/ph.js` (PostHog loader
and beacon script), plus `status/api/status.js` and `ph.js` as legacy
308 redirects.

## Rollback

List deployments: `npx wrangler@4 pages deployment list --project-name campusonehnbgu`
Roll back in the Cloudflare dashboard (Pages project → Deployments → previous
deployment → Rollback), or redeploy the previous commit's `website/` tree.
The previous Vercel deployments stay untouched until Cloudflare cutover is
accepted; DNS/canonical domains can be moved back by redeploying there.
