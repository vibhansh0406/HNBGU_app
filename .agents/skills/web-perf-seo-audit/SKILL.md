---
name: web-perf-seo-audit
description: "Audit, optimize, and implement high-performance web engineering and technical SEO best practices. Use when auditing web applications for speed, Core Web Vitals, clean architecture, database efficiency, or search engine ranking readiness."
category: performance-and-seo
risk: safe
source: community
date_added: "2026-03-22"
author: community
tags: [performance, seo, core-web-vitals, fullstack-optimization, database-tuning, clean-architecture]
compatibility: [claude-code, codex, cursor, gemini-cli]
license: MIT
---

# Web Performance & Technical SEO Engineering

A production-grade skill and auditing framework for full-stack web performance engineering, clean architecture, and technical/on-page SEO.

## Overview

Modern web applications must excel in two interconnected domains:
1. **Speed & Scalability**: Sub-second load times, stellar Core Web Vitals (LCP < 2.5s, INP < 200ms, CLS < 0.1), efficient database operations, and resilient server architecture.
2. **Search Engine Visibility**: Flawless crawlability, semantic markup, correct metadata, canonicalization, and indexing pipelines for Google and search engines.

This skill equips agents to diagnose, plan, and execute optimizations across the entire stack—from frontend bundle splitting and image compression down to database connection pooling and Google Search Console verification.

---

## When to Use This Skill

### Trigger Scenarios
- When a user asks to audit or improve website performance, speed, or Lighthouse scores.
- When preparing a website or web app for production launch or SEO go-live.
- When troubleshooting slow page loads, high database latency, N+1 query bottlenecks, or memory leaks.
- When performing technical SEO audits (meta tags, robots.txt, sitemaps, schema markup, header structure).
- When restructuring legacy code into a modular, clean architectural pattern.

### Do NOT Use When
- The task is purely visual graphic design or UI aesthetic theme creation unrelated to performance or markup.
- The project is an offline command-line utility or embedded hardware binary without web or search components.

---

## The 5-Phase Audit & Optimization Workflow

```
[Phase 1: Recon & Baseline]
        │
        ├─► Lighthouse Audit & Core Web Vitals (LCP, INP, CLS)
        └─► Crawl & Indexing Audit (Search Console, Robots, Sitemap)
        │
[Phase 2: Frontend & Asset Layer]
        │
        ├─► Image compression & WebP/AVIF conversion
        ├─► Lazy loading & Layout skeleton placeholders
        ├─► JS/CSS minification & Bundle chunk splitting
        ├─► Script deferment & Tree-shaking unused deps
        └─► React/DOM re-render reduction & input debouncing
        │
[Phase 3: Backend, Cache & Database Layer]
        │
        ├─► Database indexing & EXPLAIN query plan tuning
        ├─► N+1 query elimination & Connection pooling
        ├─► Redis/In-memory caching for expensive computed results
        ├─► API response caching (HTTP Cache-Control) & Gzip/Brotli compression
        └─► CDN edge caching & Load balancer integration
        │
[Phase 4: Technical & On-Page SEO Engine]
        │
        ├─► Enforce HTTPS, clean URL slugs & trailing slash consistency
        ├─► Title tags (50-60 chars) & Meta descriptions (150-160 chars)
        ├─► Remove accidental noindex tags & verify canonical tags
        ├─► Single <h1> per page & strict heading hierarchy (H1 -> H2 -> H3)
        ├─► Descriptive <img> alt text & Open Graph (OG) social card metadata
        ├─► JSON-LD Schema markup & internal linking topology
        └─► Broken link remediation (404 checks & 301 redirects)
        │
[Phase 5: Architectural Health & Authority]
        │
        ├─► Clean Architecture layer separation (Domain, Application, Infrastructure)
        ├─► Google Search Console verification & XML sitemap submission
        └─► Backlink acquisition strategy & keyword search intent alignment
```

---

## Complete Checklist & Implementation Matrix

### Performance & Full-Stack Optimization

| Optimization Item | Execution Standard & Best Practice | Verification Command / Check |
|---|---|---|
| **Compress all images** | Convert to modern formats (`.webp`, `.avif`); compress quality 75-85%; strip EXIF metadata. | File size < 150KB for heroes, < 50KB for cards. |
| **Add lazy loading** | Set `loading="lazy"` on all below-the-fold images and iframes. Eager load above-the-fold hero. | Browser DevTools Network waterfall inspection. |
| **Split code into chunks** | Use dynamic `import()` for heavy routes, dialogs, and non-immediate libraries. | Inspect chunks in `vite build` or `webpack --analyze`. |
| **Cache API responses** | Send `Cache-Control: public, max-age=300, stale-while-revalidate=86400` on idempotent reads. | Verify response headers via curl / DevTools Network. |
| **Add a CDN** | Route static assets, media, and cached responses through Cloudflare, Fastly, or CloudFront. | Asset response header includes `CF-Cache-Status` or `x-cache: HIT`. |
| **Minify JS and CSS** | Remove whitespace, comments, mangle local variables, and enable tree-shaking in bundler. | Ensure no `.js` or `.css` bundle contains raw comments. |
| **Index the database** | Create single and composite indexes on columns in `WHERE`, `JOIN`, and `ORDER BY`. | Run `EXPLAIN ANALYZE <query>` to ensure index scan. |
| **Reduce unnecessary re-renders** | Colocate local state; memoize expensive components via `React.memo`, `useMemo`, `useCallback`. | React DevTools Profiler "Highlight updates when components render". |
| **Debounce input handlers** | Throttle/debounce rapid input events (search queries, window resize, scroll) by 250-400ms. | Single API call dispatched after typing stops. |
| **Paginate large lists** | Implement cursor/offset pagination or virtual list windowing for large record sets. | Maximum 20-50 records rendered in the active DOM tree. |
| **Remove unused dependencies** | Audit dependencies with `npx depcheck` or `npm prune`; remove bulky date/icon monoliths. | Package bundle size reduction verified via bundler stats. |
| **Defer non-critical scripts** | Add `defer` to application script bundles; load third-party trackers with `async`. | Scripts do not block HTML parsing thread. |
| **Add a loading skeleton** | Display content-shaped placeholder cards during async data fetching to prevent layout shifts. | Zero CLS during network data hydration. |
| **Add a load balancer** | Configure Nginx/ALB reverse proxy to distribute incoming requests across backend nodes. | Health check endpoint `/healthz` returning 200 OK. |
| **Compress API payloads** | Enable Brotli (`br`) and Gzip on the server or reverse proxy for JSON and text responses. | Response header `Content-Encoding: br` or `gzip`. |
| **Add DB connection pooling** | Set up connection poolers (PgBouncer, HikariCP) with max connection boundaries. | Zero "too many connections" errors under load test. |
| **Cache expensive computed results** | Store intensive computation outputs in in-memory LRU or Redis with TTL. | Cache hit response latency < 10ms. |
| **Fix N+1 database queries** | Eager-load relations (`include`, `select_related`) or apply batch loaders (DataLoader). | Only 1 or 2 SQL queries executed per HTTP request. |
| **Enable server-side caching** | Use HTTP reverse proxy caching, FastCGI cache, or Incremental Static Regeneration (ISR). | TTFB (Time to First Byte) under 200ms globally. |
| **Run a Lighthouse audit** | Test mobile and desktop performance across Performance, Accessibility, and SEO. | Target score > 90 in all categories. |
| **Split logic into smaller pieces** | Break monolithic functions into single-purpose pure functions and modular components. | Max cyclomatic complexity < 10 per function. |
| **Clean architecture** | Decouple Domain, Application, Infrastructure, and Presentation tiers. | Domain entities contain zero framework dependencies. |

---

### Technical & On-Page SEO Checklist

| SEO Requirement | Audit Standard & Solution | Status Check |
|---|---|---|
| **Submit to Google Search Console?** | Verify domain via DNS TXT or meta tag; inspect indexing status of all primary URLs. | URL Inspection tool displays "URL is on Google". |
| **Submit your XML sitemap?** | Generate valid XML sitemap at `/sitemap.xml`; reference it in `robots.txt` and submit in GSC. | GSC shows "Success" with count of discovered pages. |
| **Optimize pages for target keywords?** | Target primary intent per page; place keyword in Title, H1, first paragraph, and URL slug. | Clear search intent match (informational/commercial). |
| **Optimize meta titles & descriptions?** | Title: 50-60 chars (`Primary Keyword - Secondary | Brand`); Description: 150-160 chars + CTA. | No truncation in Google SERP snippet previews. |
| **Remove noindex tags from prod** | Ensure staging `<meta name="robots" content="noindex">` is removed on production deploy. | `<meta name="robots" content="index, follow">` present. |
| **Add canonical tags** | Include self-referential `<link rel="canonical" href="...">` on all indexable pages. | Resolves canonical correctly, ignoring UTM tracking parameters. |
| **Use 1 H1 per page** | Exactly one `<h1>` per page reflecting the main topic. | HTML tree inspection yields `count(h1) === 1`. |
| **Fix header hierarchy** | Enforce sequential order: `<h1>` -> `<h2>` -> `<h3>` without skipping levels. | No heading level jumps detected. |
| **Add alt text to images** | Descriptive, concise text on all content images; `alt=""` on decorative graphics. | Zero missing `alt` attributes on non-decorative images. |
| **Add schema markup (JSON-LD)** | Structured data for Organization, WebSite, Breadcrumbs, Article, Product, or FAQPage. | Validated on Google Rich Results Test without errors. |
| **Add internal links** | Link relevant articles and landing pages using descriptive anchor text. | Every page has at least 3 contextual internal inbound links. |
| **Fix broken links** | Crawl for internal/external 404 links; configure 301 redirects for obsolete URLs. | Crawl log confirms zero 4xx status codes. |
| **Improve Core Web Vitals** | Target LCP < 2.5s, INP < 200ms, and CLS < 0.1 on real user mobile devices. | Passes Chrome User Experience Report (CrUX) metrics. |
| **Fix mobile responsiveness** | Valid viewport tag; responsive fluid CSS; touch targets >= 48px; no horizontal scroll. | Google Mobile-Friendly test passes. |
| **Enforce HTTPS** | Redirect HTTP to HTTPS with 301; configure HSTS header (`max-age=31536000; includeSubDomains`). | SSL Labs rating A+; all requests upgrade to HTTPS. |
| **Clean up URL slugs** | Lowercase, hyphen-delimited, human-readable slugs without dynamic session IDs or parameters. | Clean path structure: `/category/keyword-slug`. |
| **Add Open Graph (OG) image & tags** | 1200x630px image, `og:title`, `og:description`, `og:url`, `twitter:card`. | Social preview debuggers (Facebook, Twitter, LinkedIn) render correctly. |
| **Build a backlink strategy** | Publish linkable assets (research, free tools, guides); run digital PR and partner outreach. | Organic domain authority and referring domains growth over time. |

---

### UI/UX, Accessibility & Interactive Components

| Feature / Component | Engineering Standard & Accessibility Requirement | Verification & Quality Gate |
|---|---|---|
| **Dark mode** | `prefers-color-scheme` support with CSS custom properties and `localStorage` persistence. | Smooth contrast transition without FOUC (flash of unstyled content). |
| **Sticky header** | `position: sticky` navigation with scroll-elevation shadow and backdrop blur. | Stays docked during scroll without overlapping page content. |
| **Mobile menu** | Accessible slide-out or overlay drawer with ARIA attributes and focus trapping. | `aria-expanded` toggles; closes on Escape key press. |
| **Hover states** | Distinct `:hover`, `:active`, and `:focus-visible` styles with smooth transitions. | Interactive feedback present without disabling keyboard focus ring. |
| **Scroll progress bar** | Fixed progress indicator reflecting viewport scroll depth on reading views. | Passive scroll listener updates `aria-valuenow` smoothly. |
| **Back-to-top** | Floating action button appearing past 400px scroll depth with smooth scroll. | Disappears when near top; smoothly returns to document top. |
| **Loading states** | Button spinners, disabled form triggers, and asynchronous state indicators. | Prevents double form submission; conveys progress to assistive tech. |
| **Search** | Accessible search bar / modal dialog with debounced query matching and keyboard shortcuts (`Cmd+K`). | ARIA combobox pattern implemented with instant result filtering. |
| **Skip-to-content** | Hidden skip link (`href="#main-content"`) visible on keyboard focus. | First tab stop bypasses navigation for WCAG 2.4.1 compliance. |
| **Floating contact button** | Non-intrusive floating action button linking to contact channels or modal. | Positioned above footer, respects mobile safe areas (`env(safe-area-inset)`). |
| **FAQ section** | Semantic `<details>` and `<summary>` accordions paired with JSON-LD `FAQPage` schema. | Expandable without JS dependency; valid schema on Google Rich Results. |
| **Newsletter signup** | Validated email input with inline status messages, ARIA alerts, and CSRF token. | Prevents invalid submissions; displays clear success confirmation. |
| **Password toggle** | Reveal/hide password visibility button updating `type="password"/"text"`. | `aria-pressed` and `aria-label` reflect current visibility state. |
| **Cookie banner** | Non-blocking GDPR/ePrivacy consent dialog with accept/reject options. | Stores preferences in storage; zero Cumulative Layout Shift (CLS). |
| **Confirmation modals** | Accessible dialog using native `<dialog>` or `role="dialog"` with focus trap. | Focus trapped inside modal; closes on Escape; restores focus on exit. |
| **Real 404 page** | Dedicated error template returning true HTTP 404 header with helpful navigation. | Server sends HTTP 404 status code; provides search and home navigation. |
| **Print stylesheet** | `@media print` rules hiding navigation/footer and optimizing typography for paper. | Clean print preview: URLs exposed, uncluttered text, black-on-white text. |
| **UTM tracking** | Ingest and store `utm_*` query parameters in session storage; strip from canonicals. | Attribution saved for conversion analytics without duplicate URL indexing. |
| **Copy-to-clipboard** | Async `navigator.clipboard.writeText` with temporary visual success tooltip. | Instant copy action with clear "Copied!" feedback. |
| **Last updated dates** | Semantic `<time>` tags with ISO datetime attributes and schema `dateModified`. | Search engines detect fresh updates; human-readable date displayed. |

---

## Auditing Scripts

Use the bundled audit script:
```bash
# Audit an HTML file or build output directory
python scripts/audit_site.py --path ./dist/index.html

# Audit a live deployment URL
python scripts/audit_site.py --url https://example.com
```

---

## Reference Guides

- `references/performance-guide.md` - In-depth fullstack performance patterns.
- `references/seo-guide.md` - Technical SEO, metadata, sitemaps, and schemas.
- `references/architecture-guide.md` - Clean architecture and scalable database design.
- `references/ui-ux-guide.md` - Complete implementation guide for the 20 UI/UX, accessibility, and interactive components.
