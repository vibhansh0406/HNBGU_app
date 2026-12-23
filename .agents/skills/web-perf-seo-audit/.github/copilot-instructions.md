# GitHub Copilot & Codex Instructions - Web Performance & Technical SEO

When generating, reviewing, or refactoring code:

## Frontend & Core Web Vitals
- Optimize all images using modern formats (WebP, AVIF) with explicit `width` and `height` dimensions to prevent Cumulative Layout Shift (CLS).
- Apply native `loading="lazy"` on below-the-fold media; preload or eagerly load above-the-fold hero elements.
- Implement code-splitting via dynamic `import()`. Minify JS and CSS bundles.
- Defer non-essential scripts using `defer` or `async`.
- Debounce rapid input/search handlers (250–400ms). Prevent re-render cascades with memoization and state colocation.
- Virtualize large datasets exceeding 100 DOM nodes.

## Backend, Database & Infrastructure
- Prevent N+1 database queries by batch fetching or eager-loading relations.
- Ensure database tables have indexes on columns used in `WHERE`, `JOIN`, and `ORDER BY` operations.
- Always implement database connection pooling.
- Cache expensive computed results and idempotent API responses (`Cache-Control`).
- Enable Brotli/Gzip compression on API payloads. Put applications behind a CDN and load balancer.
- Organize codebase following Clean Architecture principles (Domain, Application, Infrastructure, Presentation).

## Technical & On-Page SEO
- Enforce exactly one `<h1>` per page with sequential heading hierarchy (`<h1>` -> `<h2>` -> `<h3>`).
- Optimize title tags (50–60 chars) and meta descriptions (150–160 chars).
- Include self-referential canonical tags (`<link rel="canonical">`).
- Ensure no accidental `noindex` tags appear on production pages.
- Add descriptive `alt` text to all content images.
- Provide structured data in JSON-LD format.
- Configure Open Graph and Twitter Card social preview tags.
- Enforce HTTPS and lowercase hyphen-separated URL slugs.

## Modern UI/UX, Accessibility & Interactive Components
- Provide Dark Mode (`prefers-color-scheme`) with CSS custom properties.
- Use sticky headers with scroll-depth elevation and accessible mobile drawers with focus trapping.
- Style hover, active, and `:focus-visible` keyboard focus states. Add button loading spinners.
- Include skip-to-content links (WCAG 2.4.1), scroll progress bar, back-to-top, and copy-to-clipboard actions.
- Build FAQ accordions with FAQPage schema, validated newsletter forms, password visibility toggles, zero-CLS cookie banners, and accessible confirmation modals (`<dialog>`).
- Provide true 404 pages, print stylesheets (`@media print`), session-persisted UTM tracking, and machine-readable last updated dates (`dateModified`).
