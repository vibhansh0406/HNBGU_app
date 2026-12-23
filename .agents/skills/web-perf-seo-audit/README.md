# Web Performance & Technical SEO Engineering Skill

[![Agent Skills Standard](https://img.shields.io/badge/Agent_Skills-Standard_1.0-blue.svg)](https://agentskills.io)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](https://opensource.org/licenses/MIT)
[![Multi-Platform Ready](https://img.shields.io/badge/Multi--Platform-Antigravity_|_Claude_|_OpenCode_|_Codex_|_Cursor-brightgreen.svg)](#how-to-use-with-your-ai-tools)

An enterprise-grade, multi-platform Agent Skill built according to the **[Anthropic Skills / agentskills.io](https://github.com/anthropics/skills)** open standard.

This skill equips any AI coding agent (**Google Antigravity CLI/IDE**, **Claude Code**, **OpenCode Interpreter**, **OpenAI Codex / ChatGPT**, and **Cursor / Windsurf**) to audit, optimize, and enforce world-class **web performance engineering**, **clean architecture**, and **technical & on-page SEO**.

---

## How to Use with Your AI Tools

### 1. Google Antigravity CLI & IDE
Antigravity automatically discovers skills from both workspace and global configuration:
- **Global**: Automatically installed at `~/.gemini/config/skills/web-perf-seo-audit/`
- **Workspace**: Automatically discovered via `.agents/skills/web-perf-seo-audit/`
- **Prompt**: Just ask: *"Run a web performance and technical SEO audit on this project"* or *"Optimize my site for Core Web Vitals and SEO using the web-perf-seo-audit skill"*.

### 2. Claude Code (Anthropic CLI)
- **Global**: Automatically installed at `~/.claude/skills/web-perf-seo-audit/`
- **Workspace**: Configured via `.claude/skills/web-perf-seo-audit/` and `CLAUDE.md`.
- **Usage**: Claude Code will automatically invoke the skill whenever you discuss web performance, database optimization, Core Web Vitals, or SEO.

### 3. OpenCode Interpreter / OpenCode CLI
- **Global**: Installed at `~/.opencode/skills/web-perf-seo-audit/`
- **Workspace**: OpenCode natively reads the root [`AGENTS.md`](./AGENTS.md) and [`skills/`](./skills/) directory when opened in any project.

### 4. OpenAI Codex & ChatGPT (GPT-4o / o1 / o3 / Custom GPTs)
- **System Instructions**: Copy the pre-built prompt from [`OPENAI_CODEX_PROMPT.md`](./OPENAI_CODEX_PROMPT.md) directly into your ChatGPT Custom Instructions, Custom GPT, or OpenAI API system prompt.
- **GitHub Copilot / Codex CLI**: Configured via [`.github/copilot-instructions.md`](./.github/copilot-instructions.md) and root [`AGENTS.md`](./AGENTS.md).

### 5. Cursor & Windsurf
- **Cursor Rules**: Pre-configured at [`.cursor/rules/web-perf-seo.mdc`](./.cursor/rules/web-perf-seo.mdc) and legacy [`.cursorrules`](./.cursorrules).
- Works automatically on all web files (`.html`, `.jsx`, `.tsx`, `.vue`, `.svelte`, `.astro`, `.py`, etc.).

---

## Installation by Operating System

You can install this skill globally (for Google Antigravity CLI/IDE, Claude Code, and OpenCode) and locally in your workspace in seconds.

### Windows (PowerShell or Command Prompt)

**Option A: Automated PowerShell Script (Recommended)**
Open PowerShell inside the repository directory and run:
```powershell
powershell -ExecutionPolicy Bypass -File .\install.ps1
```

**Option B: Cross-Platform Python**
```cmd
python install.py
```

**Option C: Manual Copy (PowerShell)**
```powershell
New-Item -ItemType Directory -Force "$HOME\.gemini\config\skills\web-perf-seo-audit", "$HOME\.claude\skills\web-perf-seo-audit", "$HOME\.opencode\skills\web-perf-seo-audit"
Copy-Item -Recurse -Force "skills\web-perf-seo-audit\*" "$HOME\.gemini\config\skills\web-perf-seo-audit\"
Copy-Item -Recurse -Force "skills\web-perf-seo-audit\*" "$HOME\.claude\skills\web-perf-seo-audit\"
```

---

### macOS (Terminal / zsh / bash)

**Option A: Automated Shell Script (Recommended)**
Open Terminal inside the repository directory and run:
```bash
chmod +x install.sh
./install.sh
```

**Option B: Cross-Platform Python**
```bash
python3 install.py
```

**Option C: Manual Copy (Terminal)**
```bash
mkdir -p ~/.gemini/config/skills ~/.claude/skills ~/.opencode/skills
cp -r skills/web-perf-seo-audit ~/.gemini/config/skills/
cp -r skills/web-perf-seo-audit ~/.claude/skills/
cp -r skills/web-perf-seo-audit ~/.opencode/skills/
```

---

### Linux (Ubuntu, Debian, Fedora, Arch, CentOS)

**Option A: Automated Shell Script (Recommended)**
```bash
chmod +x install.sh
./install.sh
```

**Option B: Cross-Platform Python**
```bash
python3 install.py
```

**Option C: Manual Copy (Bash)**
```bash
mkdir -p ~/.gemini/config/skills ~/.claude/skills ~/.opencode/skills
cp -r skills/web-perf-seo-audit ~/.gemini/config/skills/
cp -r skills/web-perf-seo-audit ~/.claude/skills/
cp -r skills/web-perf-seo-audit ~/.opencode/skills/
```

---

### Verification: Confirm Successful Installation

To verify that the skill is installed properly on any OS:

```bash
# On Windows (PowerShell):
Test-Path "$HOME\.gemini\config\skills\web-perf-seo-audit\SKILL.md"
Test-Path "$HOME\.claude\skills\web-perf-seo-audit\SKILL.md"

# On macOS & Linux (Terminal):
ls -la ~/.gemini/config/skills/web-perf-seo-audit/SKILL.md
ls -la ~/.claude/skills/web-perf-seo-audit/SKILL.md
ls -la ~/.opencode/skills/web-perf-seo-audit/SKILL.md
```

---

## Comprehensive Optimization Checklist

All requirements from your specification are organized into actionable engineering domains:

### 1. Frontend Performance & Core Web Vitals
- [x] **Compress all images**: Convert to WebP / AVIF formats (75–85% quality), strip EXIF metadata.
- [x] **Add lazy loading**: Native `loading="lazy"` on below-the-fold media; eager load LCP hero images (`fetchpriority="high"`).
- [x] **Split code into chunks**: Dynamic `import()` splitting for route handlers, heavy modals, and charts.
- [x] **Minify JS and CSS**: Strip comments, whitespace, and mangle identifiers; enforce dead-code tree-shaking.
- [x] **Reduce unnecessary re-renders**: Colocate state; apply `React.memo`, `useMemo`, and `useCallback` strategically.
- [x] **Debounce input handlers**: Throttle/debounce rapid events (search typing, window resize) by 250–400ms.
- [x] **Paginate large lists**: Implement cursor-based pagination and virtual scrolling for lists over 100 items.
- [x] **Remove unused dependencies**: Prune bloated npm packages using `depcheck` and bundle visualizers.
- [x] **Defer non-critical scripts**: Add `defer` to main bundles; load third-party trackers with `async`.
- [x] **Add a loading skeleton**: Content-shaped animated skeletons to eliminate Cumulative Layout Shift (CLS < 0.1).
- [x] **Run a Lighthouse audit**: Automate Performance, SEO, Accessibility, and Best Practices evaluations.
- [x] **Improve Core Web Vitals**: Target LCP < 2.5s, INP < 200ms, and CLS < 0.1 on real mobile devices.
- [x] **Fix mobile responsiveness**: Viewport meta tag, responsive fluid typography, touch targets >= 48px.

### 2. Backend, Database & Server Architecture
- [x] **Index the database**: Create single-column and composite indexes on columns in `WHERE`, `JOIN`, and `ORDER BY`.
- [x] **Fix N+1 database queries**: Eager load relations with joins or implement DataLoader batching.
- [x] **Add database connection pooling**: Configure PgBouncer, HikariCP, or Prisma connection pooling limits.
- [x] **Cache expensive computed results**: Store CPU-intensive calculation outputs in an LRU or Redis cache with TTL.
- [x] **Enable server-side caching**: Leverage reverse proxy caching, FastCGI cache, or Incremental Static Regeneration (ISR).
- [x] **Cache API responses**: Send `Cache-Control: public, max-age=..., stale-while-revalidate=...` headers.
- [x] **Compress API payloads**: Enable server-level Brotli (`br`) and Gzip compression on JSON and text responses.
- [x] **Add a CDN**: Distribute static assets and cached routes globally via Cloudflare, Fastly, or CloudFront.
- [x] **Add a load balancer**: Deploy Nginx / ALB reverse proxy with health check probes and SSL termination.
- [x] **Split logic into smaller pieces**: Enforce Single Responsibility Principle with modular, testable functions.
- [x] **Clean architecture**: Separate Domain entities, Application use cases, Infrastructure, and Presentation tiers.

### 3. Technical & On-Page SEO Engine
- [x] **Submit website to Google Search Console (GSC)**: Verify domain ownership via DNS TXT or meta tag.
- [x] **Submit your XML sitemap**: Auto-generate `/sitemap.xml`, reference in `robots.txt`, and submit to GSC.
- [x] **Optimize pages for target keywords**: Align search intent (informational/commercial) with title, H1, and copy.
- [x] **Optimize meta titles & descriptions**: Title (50–60 chars) and compelling Meta Description (150–160 chars) with CTA.
- [x] **Remove noindex tags from production**: Ensure staging robots tags are stripped on production release.
- [x] **Add canonical tags**: Enforce self-referential canonical tags to prevent duplicate content indexing.
- [x] **Use 1 H1 per page**: Exactly one `<h1>` per page reflecting the primary topic.
- [x] **Fix header hierarchy**: Maintain sequential heading levels (`<h1>` -> `<h2>` -> `<h3>`) without skipping.
- [x] **Add alt text to images**: Descriptive, contextual text on non-decorative images; `alt=""` on decorative graphics.
- [x] **Add schema markup (JSON-LD)**: Structured data for Organization, WebSite, Breadcrumbs, Article, and FAQs.
- [x] **Add internal links**: Build topic clusters with contextual, keyword-rich anchor text.
- [x] **Fix broken links**: Crawl for 404 links; configure 301 Permanent Redirects for legacy URLs.
- [x] **Enforce HTTPS**: Redirect all HTTP requests to HTTPS (301) and configure HSTS headers.
- [x] **Clean up URL slugs**: Human-readable, lowercase, hyphen-separated URLs without parameter clutter.
- [x] **Add Open Graph (OG) image & tags**: 1200 × 630px social share image, `og:title`, and `twitter:card`.
- [x] **Verify Search Console**: Regularly monitor crawl stats, indexing reports, and Core Web Vitals in GSC.
- [x] **Build a backlink strategy**: Publish linkable data assets, run digital PR, and reclaim unlinked brand citations.

### 4. Modern UI/UX, Accessibility & Interactive Components
- [x] **Dark mode**: `prefers-color-scheme` support with CSS custom properties and `localStorage` persistence.
- [x] **Sticky header**: Fixed navigation with scroll-direction awareness, backdrop blur, and elevation shadow.
- [x] **Mobile menu**: Accessible slide-out drawer with focus trapping, `aria-expanded`, and body scroll lock.
- [x] **Hover states**: Micro-interactions for `:hover`, `:active`, and keyboard `:focus-visible` styling.
- [x] **Scroll progress bar**: Non-blocking reading progress indicator tracking page scroll percentage.
- [x] **Back-to-top button**: Floating action button appearing past 400px with smooth return to page top.
- [x] **Loading states**: Button spinners, disabled state handlers, and async state indicators for all actions.
- [x] **Search**: Accessible search dialog with debounced input, keyboard shortcuts (`Cmd+K`), and combobox ARIA.
- [x] **Skip-to-content**: Hidden bypass link visible on focus for WCAG 2.4.1 keyboard accessibility.
- [x] **Floating contact button**: Persistent Quick Action CTA positioned above footer with mobile safe-area support.
- [x] **FAQ section**: Expandable `<details>`/`<summary>` accordions with JSON-LD `FAQPage` schema markup.
- [x] **Newsletter signup**: Validated email subscription form with inline ARIA error alerts and CSRF safety.
- [x] **Password toggle**: Show/hide password visibility toggle with `aria-pressed` and dynamic input type.
- [x] **Cookie banner**: GDPR/ePrivacy compliant non-blocking consent banner with zero layout shifts (CLS).
- [x] **Confirmation modals**: Accessible modal dialogs using native `<dialog>` with focus trap and backdrop.
- [x] **Real 404 page**: Dedicated error page returning true HTTP 404 status code with search and category links.
- [x] **Print stylesheet**: Clean `@media print` rules hiding navigation/footers and formatting readable text.
- [x] **UTM tracking**: Capture and persist attribution parameters in session storage; strip from canonicals.
- [x] **Copy-to-clipboard**: Clipboard API integration with animated status feedback ("Copied!").
- [x] **Last updated dates**: Machine-readable `<time>` elements with ISO datetimes and schema `dateModified`.

---

## Repository File Tree

```
webskill/
├── AGENTS.md                         # Universal Agent instructions (OpenCode, Codex, Antigravity)
├── CLAUDE.md                         # Claude Code native project instructions
├── .cursorrules                      # Cursor AI legacy configuration
├── .cursor/rules/
│   └── web-perf-seo.mdc              # Cursor AI rule with file-glob matching
├── .github/
│   └── copilot-instructions.md       # GitHub Copilot & Codex instructions
├── OPENAI_CODEX_PROMPT.md            # Ready-to-paste prompt for ChatGPT & OpenAI Custom GPTs
├── install.py                        # Cross-platform one-command installer
├── install.ps1                       # Windows PowerShell installer
├── install.sh                        # Linux/macOS installer
├── SKILL.md                          # Root skill entrypoint (Agent Skills standard)
├── README.md                         # Project documentation and quickstart
├── scripts/
│   └── audit_site.py                 # Automated Python HTML/URL SEO & Performance auditor
├── references/
│   ├── performance-guide.md          # Core Web Vitals & asset delivery guide
│   ├── seo-guide.md                  # Technical SEO & metadata playbook
│   ├── architecture-guide.md         # Clean Architecture & database scalability patterns
│   └── ui-ux-guide.md                # 20 Modern UI/UX, accessibility & interactive components
├── .agents/skills/web-perf-seo-audit # Local Antigravity skill directory
├── .claude/skills/web-perf-seo-audit # Local Claude Code skill directory
└── skills/web-perf-seo-audit/        # Canonical Agent Skills distribution folder
```

---

## Built-in Auditor Tool

You can audit any local HTML file or live website using the zero-dependency Python script:

```bash
# Audit a local HTML build output:
python scripts/audit_site.py --path ./dist/index.html

# Audit a live production website:
python scripts/audit_site.py --url https://example.com
```

---

## License
MIT License. Free to use, modify, and distribute across all AI agent platforms.
