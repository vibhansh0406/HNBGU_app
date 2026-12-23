# Code Quality, Links, Forms, and UX Checks

Verify these directly against source files, templates, and styles.

## Routing and Links

* Internal `<a href>` and framework `<Link href>` targets resolve to real pages, routes, or section IDs (no broken internal links or dead `#` placeholders).
* No leftover `http://localhost`, `127.0.0.1`, or staging URLs in links, fetch calls, or config files.
* A custom 404 page exists (`404.html`, `not-found.tsx`, or framework equivalent) with navigation back to the main site.

## Forms and Interactive Elements

* Forms validate user input before submission and handle server errors cleanly.
* Submit and payment buttons disable or show a pending state after the first click to prevent duplicate submissions.
* Interactive elements use semantic `<button>` or `<a>` tags rather than clickable `<div>` elements without keyboard support.
* Primary landing or marketing pages have one clear primary call to action rather than competing equal weight buttons.

## Runtime Errors and Logging

* No leftover `console.log` debugging clutter or unhandled `console.error` paths in production components and API routes.
* Async operations and API handlers have proper `try/catch` or error boundaries (`error.tsx`) that show a safe fallback instead of crashing the page.
* Error monitoring or structured logging is wired up on full stack apps.

## Assets, Contrast, and Responsiveness

* Large raster images are compressed (`.webp` or `.avif` preferred, or optimized via framework `<Image>`), with explicit `width`/`height` or `aspect-ratio` to prevent layout shift.
* Responsive styles exist for mobile viewports (`320px` to `480px`) without fixed pixel widths that cause horizontal overflow.
* Text and button foreground/background color pairs in CSS do not use low contrast combinations (such as light gray text on white).
