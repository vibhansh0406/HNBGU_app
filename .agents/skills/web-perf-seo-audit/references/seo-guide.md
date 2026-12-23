# Technical & On-Page SEO Engineering Guide

A comprehensive technical manual for achieving top indexing, zero crawl errors, and organic search ranking readiness.

---

## 1. Search Engine Indexing & Crawlability

### 1.1 Google Search Console (GSC) Setup
1. **Verification**: Verify domain ownership using DNS TXT record or HTML meta tag verification.
2. **Sitemap Submission**: Add `https://yourdomain.com/sitemap.xml` under Sitemaps in GSC.
3. **URL Inspection**: Test live URLs using GSC URL Inspection tool to confirm Googlebot renders HTML, executes JavaScript, and discovers all critical links.

### 1.2 XML Sitemap Standards
Ensure your sitemap complies with the sitemap protocol 0.9:
```xml
<?xml version="1.0" encoding="UTF-8"?>
<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">
  <url>
    <loc>https://www.yourdomain.com/</loc>
    <lastmod>2026-03-22T00:00:00+00:00</lastmod>
    <changefreq>daily</changefreq>
    <priority>1.0</priority>
  </url>
  <url>
    <loc>https://www.yourdomain.com/solutions/performance</loc>
    <lastmod>2026-03-20T12:00:00+00:00</lastmod>
    <changefreq>weekly</changefreq>
    <priority>0.8</priority>
  </url>
</urlset>
```

### 1.3 Robots.txt Configuration
```txt
User-agent: *
Allow: /
Disallow: /api/
Disallow: /admin/
Disallow: /checkout/
Disallow: /*?*filter=

Sitemap: https://www.yourdomain.com/sitemap.xml
```

### 1.4 Noindex Management
- **Audit**: Before deploying to production, verify that `<meta name="robots" content="noindex">` is removed from all live pages.
- **Rule**: Never block a page in `robots.txt` if you want Google to see a `noindex` directive on that page (Googlebot will not crawl the page to see the tag if it is blocked).

---

## 2. On-Page Elements & Markup

### 2.1 Canonical Tags
Canonical tags resolve duplicate content issues caused by query parameters, session IDs, trailing slashes, or HTTP vs HTTPS variations.
```html
<link rel="canonical" href="https://www.yourdomain.com/blog/clean-architecture" />
```

### 2.2 Title Tags & Meta Descriptions
- **Title Tag**:
  - Length: 50–60 characters (580 pixels max).
  - Format: `Primary Keyword - Compelling Value Proposition | Brand Name`.
- **Meta Description**:
  - Length: 150–160 characters (960 pixels max).
  - Include primary keyword naturally + active call-to-action (CTA).

### 2.3 Semantic Heading Hierarchy
- **Rule**: Exactly **1** `<h1>` tag per page.
- Nested sections must follow sequential order:
  - `<h1>` Page Main Topic
    - `<h2>` Major Section
      - `<h3>` Sub-point or feature
      - `<h3>` Sub-point or feature
    - `<h2>` Secondary Section

### 2.4 Image Alt Attributes
- Format: Descriptive, contextual, under 125 characters.
- Good: `alt="PostgreSQL connection pooling architecture diagram with PgBouncer"`
- Bad: `alt="image"` or `alt="diagram"` or `alt="postgres database sql pool connection pgbouncer query"` (keyword stuffing).

---

## 3. Structured Data (Schema.org JSON-LD)

Search engines use schema markup to generate rich snippets in search results (stars, breadcrumbs, FAQs, pricing).

### 3.1 Organization & WebSite
```html
<script type="application/ld+json">
{
  "@context": "https://schema.org",
  "@graph": [
    {
      "@type": "Organization",
      "@id": "https://www.yourdomain.com/#organization",
      "name": "Antigravity Inc.",
      "url": "https://www.yourdomain.com",
      "logo": "https://www.yourdomain.com/assets/logo.png"
    },
    {
      "@type": "WebSite",
      "@id": "https://www.yourdomain.com/#website",
      "url": "https://www.yourdomain.com",
      "name": "Antigravity Web Optimizer",
      "publisher": {
        "@id": "https://www.yourdomain.com/#organization"
      }
    }
  ]
}
</script>
```

### 3.2 Breadcrumbs Schema
```html
<script type="application/ld+json">
{
  "@context": "https://schema.org",
  "@type": "BreadcrumbList",
  "itemListElement": [
    {
      "@type": "ListItem",
      "position": 1,
      "name": "Home",
      "item": "https://www.yourdomain.com"
    },
    {
      "@type": "ListItem",
      "position": 2,
      "name": "Articles",
      "item": "https://www.yourdomain.com/articles"
    },
    {
      "@type": "ListItem",
      "position": 3,
      "name": "Database Connection Pooling",
      "item": "https://www.yourdomain.com/articles/database-connection-pooling"
    }
  ]
}
</script>
```

---

## 4. Technical Quality, Links & Authority

### 4.1 URL Slugs & HTTPS Enforcement
- Enforce lowercase, hyphenated URL paths (e.g. `/services/web-performance`).
- Disallow underscores, spaces, or query parameters in canonical URLs.
- Enforce HTTPS with 301 redirects and HSTS header.

### 4.2 Internal Linking & Broken Link Remediation
- Use descriptive anchor text pointing to key landing pages.
- Regularly crawl internal links; ensure no 404 links exist. Redirect moved pages using 301 Permanent Redirects.

### 4.3 Social Cards (Open Graph & Twitter)
```html
<meta property="og:type" content="article" />
<meta property="og:url" content="https://www.yourdomain.com/articles/database-tuning" />
<meta property="og:title" content="Database Indexing and Connection Pooling Guide" />
<meta property="og:description" content="Discover how to resolve N+1 queries and configure connection pools for zero-downtime performance." />
<meta property="og:image" content="https://www.yourdomain.com/og/database-tuning.jpg" />
<meta name="twitter:card" content="summary_large_image" />
<meta name="twitter:image" content="https://www.yourdomain.com/og/database-tuning.jpg" />
```

### 4.4 Backlink Strategy
1. **Linkable Assets**: Create definitive industry statistics, interactive benchmark tools, and comprehensive technical cheat sheets.
2. **Digital PR**: Outreach to tech publications, industry podcasts, and authoritative aggregator sites.
3. **Broken Link Building**: Identify 404s on authoritative competitor or industry resources and suggest your content as a replacement.
4. **Partner & Integration Listings**: Ensure your platform is indexed on marketplace directories and tech partner ecosystems.
