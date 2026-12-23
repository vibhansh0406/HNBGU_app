# Performance Engineering & Core Web Vitals Deep Dive

This reference guide provides implementation blueprints and architectural recipes for achieving sub-second load times and 100/100 Lighthouse performance scores.

---

## 1. Image Optimization & Modern Pipeline

### 1.1 WebP and AVIF Automation
AVIF provides 50% smaller sizes than JPEG and 20% smaller than WebP at comparable visual fidelity.
- Use tools like `sharp` in Node.js build steps or CDN on-the-fly transformations (e.g. Cloudflare Polish / Images).
- Always include fallback to WebP and JPG/PNG for older client support.

### 1.2 Layout Stability (Cumulative Layout Shift)
CLS occurs when images or dynamic elements pop into the DOM without predefined boundaries.
- **Rule**: Every `<img>` and `<video>` MUST have explicit `width` and `height` attributes or a CSS `aspect-ratio` defined:
```css
img.responsive {
  width: 100%;
  height: auto;
  aspect-ratio: 16 / 9;
}
```

### 1.3 Prioritization Matrix
- **Above-The-Fold (Hero)**: `loading="eager" fetchpriority="high"`
- **Below-The-Fold**: `loading="lazy" decoding="async"`

---

## 2. JavaScript & CSS Delivery Optimization

### 2.1 Code Splitting by Route & Component
- In Next.js / React: use `next/dynamic` or `React.lazy()` with `Suspense`.
- In Vite / Rollup: configure `rollupOptions.output.manualChunks`:
```javascript
// vite.config.js
export default defineConfig({
  build: {
    rollupOptions: {
      output: {
        manualChunks: {
          vendor: ['react', 'react-dom'],
          charts: ['recharts', 'd3'],
        },
      },
    },
  },
});
```

### 2.2 Script Loading Behavior
- Never use synchronous `<script src="...">` tags in the `<head>`.
- **`defer`**: Scripts execute in document order after HTML parsing is complete. Best for application bundles.
- **`async`**: Scripts execute immediately when downloaded, pausing parser. Best for independent trackers.

### 2.3 Eliminating Unused Code (Tree-shaking & Depcheck)
- Run `npx depcheck` to find unreferenced npm packages.
- Avoid wildcard imports (`import * as _ from 'lodash'`); import cherry-picked ES modules (`import debounce from 'lodash-es/debounce'`).

---

## 3. UI Responsiveness & Re-render Elimination

### 3.1 Debouncing & Throttling
- **Debounce**: Delays execution until user stops typing for N milliseconds (ideal for search inputs, form auto-save).
- **Throttle**: Ensures function fires at most once every N milliseconds (ideal for scroll listeners, window resize).

### 3.2 State Colocation
- Keep state as close as possible to where it is used. Pushing local UI state (e.g., input values or modal toggles) into global Redux/Zustand stores forces entire application trees to re-render needlessly.

### 3.3 Virtual Scrolling
- When rendering lists > 100 items, render only the visible viewport window + buffer (using TanStack Virtual or react-window).

---

## 4. Caching, CDNs & Edge Distribution

### 4.1 HTTP Caching Headers
- Static hashed assets (`/assets/bundle.a1b2c3.js`):
  `Cache-Control: public, max-age=31536000, immutable`
- Dynamic API responses with frequent reads:
  `Cache-Control: public, max-age=60, stale-while-revalidate=600`
- User-specific private authenticated data:
  `Cache-Control: private, no-cache, no-store, must-revalidate`

### 4.2 Content Delivery Networks (CDN)
- Offload SSL handshake, static asset delivery, and DDoS mitigation to edge servers nearest to the user.
- Cache static assets at edge with automatic Brotli compression.

---

## 5. Core Web Vitals Targets

| Metric | Full Name | Target (Good) | Primary Bottleneck | Resolution |
|---|---|---|---|---|
| **LCP** | Largest Contentful Paint | < 2.5s | Oversized hero image, slow server TTFB | Compress hero to WebP, add `fetchpriority="high"`, server cache |
| **INP** | Interaction to Next Paint | < 200ms | Long JS execution on main thread | Break long tasks, debounce handlers, use `requestIdleCallback` |
| **CLS** | Cumulative Layout Shift | < 0.1 | Images without dimensions, late ads/fonts | Set width/height, reserve skeleton space, font `display: swap` |
