# SEO and Metadata Checks

Check these items on public facing pages and root layouts.

## Core Meta Tags

* `<title>` is present, unique per page, and descriptive (not a placeholder like `Vite App` or `Create Next App`).
* `<meta name="description">` is present on main routes with a concise summary.
* `<meta name="author">` is present where relevant (blogs, portfolios, editorial sites).
* `<link rel="canonical">` (or framework equivalent like `alternates.canonical`) is configured to avoid duplicate URL indexing across `www` and apex domains.

## Open Graph and Social Previews

* `og:title`, `og:description`, `og:image`, and `og:url` are defined on root or page metadata.
* Twitter / X card tags (`twitter:card` such as `summary_large_image`, `twitter:title`, `twitter:description`, and `twitter:image`) are defined alongside Open Graph tags.
* Referenced `og:image` and `twitter:image` files actually exist in `public/` (or resolve to a valid absolute URL) and do not point to `localhost`.

## Crawlability and Icons

* `favicon.ico` and/or `favicon.png` (or framework icon convention like `app/icon.png`) exists and is linked.
* `robots.txt` (or `app/robots.ts`) exists and does not accidentally block the entire site (`Disallow: /`) in production.
* `sitemap.xml` (or `app/sitemap.ts`) exists and contains production URLs, not `localhost` or staging domains.

## Media Accessibility

* Content `<img>` and framework `<Image>` tags include descriptive `alt` text.
* Purely decorative images explicitly use `alt=""` rather than omitting `alt`.
