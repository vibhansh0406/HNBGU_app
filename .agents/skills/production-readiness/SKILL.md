---
name: production-readiness
description: >-
  Runs a read only pre launch audit for web projects (static sites and full stack
  web apps) covering SEO, security, forms, links, and code quality. Use when the
  user asks to audit a site or web app before launch, check production readiness,
  or run a pre launch review. Skip for visual design critiques, native mobile apps,
  or non web libraries.
---

# Production Readiness

Audit a web codebase before launch and return an evidence backed review. Never edit files during the audit pass.

## Workflow

### 1. Detect the stack and scope

Inspect top level project files first (`package.json`, framework config files, `index.html`, `public/`, `src/`, `app/`, `pages/`, `supabase/`, `prisma/`).

Classify the project before checking anything:
* **Static website**: HTML/CSS/JS, Astro, Eleventy, or static Next.js/Vite without backend routes, auth, or a database.
* **Frontend app**: SPA or SSR frontend calling external APIs without local database or auth backend code.
* **Full stack web app**: Includes API routes, server actions, database schemas, auth flows, or payment handlers.

If the user asks for a partial audit (for example, SEO only or security only), run only that category and note the narrowed scope at the top of the report.

### 2. Load only the reference files you need

Read the relevant reference files before scanning:
* SEO and social metadata: [references/seo.md](./references/seo.md)
* Security, secrets, backend, and legal pages: [references/security.md](./references/security.md)
* Links, forms, 404, responsiveness, and code quality: [references/quality.md](./references/quality.md)
* External and hosting checks: [references/manual-checks.md](./references/manual-checks.md)

### 3. Respect framework defaults

Check framework conventions before reporting a missing file or setting so you do not produce false positives:
* Next.js App Router supports `app/not-found.tsx`, `app/robots.ts`, `app/sitemap.ts`, `app/icon.png`, and `app/opengraph-image.png`.
* Frameworks like Astro, Nuxt, SvelteKit, and Vite may generate meta tags, sitemaps, or headers through config files or plugins.
* Skip database, auth, storage, payment, or cookie banner checks when no matching code exists in the repository, and state why they were skipped.

### 4. Verify every claim with evidence

Every finding must cite exact proof from the repository:
* File path and line number (for example, `src/lib/stripe.ts:4`)
* The exact symbol, config key, or missing file paths checked

Never guess, assume, or bluff. If a check cannot be verified from local files (such as HTTPS redirects, live email delivery, or database backups), do not mark it pass or fail. Place it under **Check outside the codebase**.

## Output Format

Write the report like a clear code review from a senior engineer:
* Plain, direct sentences. No AI filler, no hype, no dramatic phrasing, and no repetitive `Proof:` / `Action:` labels on every line.
* Explain what the code currently does, what breaks in production if shipped as is, and the exact fix.
* Group findings by real launch impact: **Fix before launch** (blockers) and **Should fix soon** (important gaps).
* Include a concise **Verified and passing** section listing the checks confirmed in code with file paths.
* Include a **Check outside the codebase** section with only the manual checks relevant to this stack.
* End with: `No files were edited. Tell me which numbers you want fixed.`

### Template

```markdown
# Production readiness review

Reviewed `<checked directories>` for this <detected stack>. <One sentence verdict on whether it is safe to ship now or what blocks launch.>

## Fix before launch

### 1. <Clear factual title>

<Exact file path and line number showing what the code does, and what breaks in production if shipped.>

<Exact concrete fix naming the file or setting to change.>

## Should fix soon

### 2. <Clear factual title>

<Exact file path and line number or missing paths checked, plus real impact.>

<Exact concrete fix.>

## Verified and passing

* <Check confirmed passing with file path.>
* <Skipped check with exact reason it does not apply.>

## Check outside the codebase

These cannot be verified from local files:

* [ ] <Relevant external or hosting check.>

No files were edited. Tell me which numbers you want fixed.
```

## After the Audit

Wait for the user to choose which numbered items to fix. Only modify files for the items the user explicitly approves.
