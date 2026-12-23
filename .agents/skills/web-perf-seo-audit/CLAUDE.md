# CLAUDE.md - Claude Code Project Instructions

## Web Performance & Technical SEO Engineering Skill

When working in this repository or invoked on web development tasks, apply the **Web Performance & Technical SEO Engineering** rules from [`SKILL.md`](./SKILL.md).

### Core Rules

1. **Frontend Speed**:
   - Always suggest/implement modern image formats (`.webp`/`.avif`) and set `width` and `height` to prevent CLS.
   - Use `loading="lazy"` on below-the-fold media; eager load LCP heroes with `fetchpriority="high"`.
   - Split heavy modules with dynamic `import()`. Minify JS/CSS. Defer non-critical scripts.
   - Debounce search/input handlers (250–400ms). Colocate state to minimize re-renders. Use skeleton loaders.

2. **Backend & Database**:
   - Verify database queries avoid N+1 anti-patterns. Use joins and batch fetching.
   - Recommend database indexing on queried columns (`WHERE`, `JOIN`, `ORDER BY`).
   - Use connection pooling (PgBouncer, HikariCP) and cache expensive computations in Redis/memory.
   - Compress API responses (Brotli/Gzip) and configure HTTP caching headers.
   - Enforce Clean Architecture (Domain -> Application -> Infrastructure -> Presentation).

3. **SEO & Metadata**:
   - Ensure exactly 1 `<h1>` per page with sequential header hierarchy (H1 -> H2 -> H3).
   - Ensure `<title>` is 50–60 chars, `<meta name="description">` is 150–160 chars.
   - Enforce self-referential `<link rel="canonical">` and check for accidental `noindex` tags in production.
   - Include descriptive image `alt` attributes, JSON-LD schema markup, and Open Graph tags (`og:image` 1200x630).
   - Maintain clean lowercase hyphenated URL slugs and enforce HTTPS.

4. **UI/UX, Accessibility & Components**:
   - Provide Dark Mode (`prefers-color-scheme`), sticky headers, and accessible mobile drawers.
   - Style `:hover`, `:active`, and keyboard `:focus-visible` states. Show spinners on loading states.
   - Include skip-to-content links (WCAG 2.4.1), scroll progress bar, back-to-top, and copy-to-clipboard.
   - Implement FAQ accordions with FAQPage schema, newsletter signups, password toggles, zero-CLS cookie banners, accessible modals (`<dialog>`), real 404 pages, print stylesheets, UTM parameter handling, and machine-readable last updated dates.

### Automated Testing
Run the bundled audit tool anytime to evaluate an HTML page:
```bash
python scripts/audit_site.py --path dist/index.html
python scripts/audit_site.py --url https://example.com
```
