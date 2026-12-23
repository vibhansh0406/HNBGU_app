# AGENTS.md - Universal AI Agent Directive

> **Universal Agent Standard**: This file is automatically recognized by OpenCode, Google Antigravity, Claude Code, GitHub Copilot, Cursor, and OpenAI Codex.

## Skill Integration: `web-perf-seo-audit`

When working on any web project, auditing codebases, building features, or preparing for production, you MUST adopt the **Web Performance & Technical SEO Engineering Standards** defined in [`SKILL.md`](./SKILL.md) and its reference manuals in [`references/`](./references/).

### Primary Directives for Agents

#### 1. Frontend Performance & Core Web Vitals
- **Images**: Always use modern formats (`.webp`, `.avif`). Never render images without explicit `width` and `height` attributes or CSS `aspect-ratio` to prevent CLS.
- **Lazy Loading**: Add `loading="lazy"` on below-the-fold images and iframes. Eagerly load hero images with `fetchpriority="high"`.
- **Bundles & Code Splitting**: Split code into route/component chunks with dynamic `import()`. Minify JS and CSS. Tree-shake unused code and prune dead dependencies.
- **Script Execution**: Defer non-critical scripts (`defer` or `async`).
- **UI Responsiveness**: Debounce input and search handlers (250–400ms). Prevent redundant re-renders with `React.memo` / `useMemo` / `useCallback`. Virtualize lists exceeding 100 items. Provide content-shaped loading skeletons.

#### 2. Backend, Database & Infrastructure
- **Database Indexing**: Add single and composite indexes on columns queried in `WHERE`, `JOIN`, and `ORDER BY`. Always check query plans with `EXPLAIN ANALYZE`.
- **Eliminate N+1 Queries**: Never query the database inside a loop. Use batch queries (`include`, `select_related`, `IN (?)`) or DataLoader.
- **Connection Pooling**: Always route database traffic through connection pools (PgBouncer, HikariCP, Prisma connection manager).
- **Caching**: Implement tiered caching: L1 memory cache -> L2 distributed Redis for computed results -> HTTP `Cache-Control` headers for idempotent API endpoints.
- **Payload Compression & Distribution**: Compress API payloads with Brotli/Gzip. Put static assets behind a CDN and application nodes behind a load balancer with health checks (`/healthz`).
- **Clean Architecture**: Decouple Domain Entities, Application Use Cases, Infrastructure Repositories, and Presentation Controllers. Keep functions small and single-purpose.

#### 3. Technical & On-Page SEO Engine
- **Search Console & Sitemaps**: Submit and verify XML sitemap (`/sitemap.xml`) in Google Search Console. Reference sitemap in `robots.txt`.
- **Robots & Canonicals**: Never allow accidental `<meta name="robots" content="noindex">` on production pages. Enforce self-referential `<link rel="canonical">` tags.
- **Headings**: Enforce strict heading hierarchy with **exactly one `<h1>` per page** (`<h1>` -> `<h2>` -> `<h3>`).
- **Meta Tags**: Title tags: 50–60 characters. Meta descriptions: 150–160 characters with clear call-to-action.
- **Accessibility & Media**: Descriptive `alt` text on all content images (`alt=""` only for decorative graphics).
- **Structured Data**: Add JSON-LD schema markup (`Organization`, `WebSite`, `BreadcrumbList`, `Article`, `Product`, `FAQPage`).
- **Links & Security**: Check for 404 broken links and redirect with 301. Enforce HTTPS with HSTS. Clean URL slugs (lowercase, hyphen-delimited). Add 1200x630 Open Graph (`og:image`) social preview cards.

#### 4. Modern UI/UX, Accessibility & Interactive Components
- **Theme & Navigation**: Support system-aware Dark Mode with CSS custom properties. Use sticky headers with scroll-depth elevation. Build accessible mobile menus with `aria-expanded` and focus trap. Add skip-to-content links (WCAG 2.4.1).
- **Interactive Feedback**: Implement explicit `:hover`, `:active`, and `:focus-visible` states. Show loading spinners/disabled states on async actions. Add scroll progress bar and back-to-top buttons. Add copy-to-clipboard with toast feedback.
- **Conversion & Utility**: Build FAQ accordions (`<details>`) backed by FAQPage schema. Add newsletter signups with inline ARIA validation. Add password visibility toggles, cookie consent banners (zero CLS), accessible confirmation modals (`<dialog>`), and a floating contact CTA button.
- **Resilience & Growth**: Always provide a true HTTP 404 page (never soft 404). Add `@media print` stylesheets. Ingest and persist UTM parameters in session storage (strip from canonicals). Display ISO machine-readable last updated dates (`dateModified`).

---

### Command Execution
To run an automated audit on any HTML file or live URL:
```bash
python scripts/audit_site.py --path <path-to-html>
# or
python scripts/audit_site.py --url <https://example.com>
```
