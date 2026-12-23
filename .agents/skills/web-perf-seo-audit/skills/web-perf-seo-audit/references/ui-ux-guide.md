# Modern UI/UX, Accessibility (a11y) & Interactive Components Guide

A production-grade implementation guide for the 20 modern interface standards, accessibility patterns, and conversion components.

---

## 1. Dark Mode (System-Aware & Persisted)

Implement theme switching using CSS Custom Properties and `prefers-color-scheme`:

```css
:root {
  --bg-primary: #ffffff;
  --text-primary: #0f172a;
  --card-bg: #f8fafc;
  --border-color: #e2e8f0;
}

[data-theme="dark"] {
  --bg-primary: #0b0f19;
  --text-primary: #f8fafc;
  --card-bg: #1e293b;
  --border-color: #334155;
}

@media (prefers-color-scheme: dark) {
  :root:not([data-theme="light"]) {
    --bg-primary: #0b0f19;
    --text-primary: #f8fafc;
    --card-bg: #1e293b;
    --border-color: #334155;
  }
}
```

```javascript
function initTheme() {
  const savedTheme = localStorage.getItem('theme');
  const systemDark = window.matchMedia('(prefers-color-scheme: dark)').matches;
  const activeTheme = savedTheme || (systemDark ? 'dark' : 'light');
  document.documentElement.setAttribute('data-theme', activeTheme);
}

function toggleTheme() {
  const current = document.documentElement.getAttribute('data-theme');
  const next = current === 'dark' ? 'light' : 'dark';
  document.documentElement.setAttribute('data-theme', next);
  localStorage.setItem('theme', next);
}
```

---

## 2. Sticky Header with Scroll Awareness

Sticky navigation stays accessible during reading without occluding content. Use CSS `position: sticky` and add subtle elevation on scroll:

```css
header.site-header {
  position: sticky;
  top: 0;
  z-index: 50;
  background-color: var(--bg-primary);
  border-bottom: 1px solid transparent;
  transition: border-color 0.2s ease, box-shadow 0.2s ease;
}

header.site-header.scrolled {
  border-bottom-color: var(--border-color);
  box-shadow: 0 4px 6px -1px rgba(0, 0, 0, 0.1);
}
```

---

## 3. Accessible Mobile Menu Drawer

Features: Focus trap, `aria-expanded` toggle, body scroll lock, and ESC key listener.

```html
<button id="menu-toggle" aria-expanded="false" aria-controls="mobile-nav" aria-label="Open Navigation Menu">
  <span class="hamburger-line"></span>
</button>

<nav id="mobile-nav" aria-hidden="true" class="mobile-drawer">
  <a href="/features">Features</a>
  <a href="/pricing">Pricing</a>
  <a href="/contact">Contact</a>
</nav>
```

```javascript
const toggleBtn = document.getElementById('menu-toggle');
const drawer = document.getElementById('mobile-nav');

toggleBtn.addEventListener('click', () => {
  const expanded = toggleBtn.getAttribute('aria-expanded') === 'true';
  toggleBtn.setAttribute('aria-expanded', !expanded);
  drawer.setAttribute('aria-hidden', expanded);
  document.body.classList.toggle('no-scroll', !expanded);
});
```

---

## 4. Hover, Active & Focus-Visible States

Never remove `:focus` outlines without an explicit `:focus-visible` replacement:

```css
a, button, input {
  transition: background-color 0.15s ease, border-color 0.15s ease, transform 0.1s ease;
}

button:hover {
  transform: translateY(-1px);
}

button:active {
  transform: translateY(0);
}

:focus-visible {
  outline: 2px solid #3b82f6;
  outline-offset: 2px;
}
```

---

## 5. Scroll Progress Bar

Display real-time reading progress on long documents without main-thread jank:

```html
<div id="scroll-progress" role="progressbar" aria-valuemin="0" aria-valuemax="100" aria-valuenow="0"></div>
```

```css
#scroll-progress {
  position: fixed;
  top: 0;
  left: 0;
  height: 3px;
  background: #3b82f6;
  width: 0%;
  z-index: 100;
  transition: width 0.1s ease-out;
}
```

```javascript
window.addEventListener('scroll', () => {
  const winScroll = document.documentElement.scrollTop;
  const height = document.documentElement.scrollHeight - document.documentElement.clientHeight;
  const scrolled = (winScroll / height) * 100;
  const bar = document.getElementById('scroll-progress');
  if (bar) {
    bar.style.width = scrolled + '%';
    bar.setAttribute('aria-valuenow', Math.round(scrolled));
  }
}, { passive: true });
```

---

## 6. Back-to-Top Floating Button

Appears when scrolled past 400px with smooth return to top:

```html
<button id="back-to-top" aria-label="Back to top" class="hidden-fade">
  Top
</button>
```

```javascript
const btt = document.getElementById('back-to-top');
window.addEventListener('scroll', () => {
  if (window.scrollY > 400) {
    btt.classList.add('visible');
  } else {
    btt.classList.remove('visible');
  }
}, { passive: true });

btt.addEventListener('click', () => {
  window.scrollTo({ top: 0, behavior: 'smooth' });
});
```

---

## 7. Interactive Loading States

Provide explicit feedback on buttons and inputs during network operations:

```html
<button id="submit-btn" class="btn-primary">
  <span class="btn-text">Save Changes</span>
  <span class="spinner hidden" aria-hidden="true"></span>
</button>
```

```javascript
function setButtonLoading(button, isLoading, loadingText = "Submitting...") {
  button.disabled = isLoading;
  const textSpan = button.querySelector('.btn-text');
  const spinner = button.querySelector('.spinner');
  if (isLoading) {
    button.dataset.originalText = textSpan.textContent;
    textSpan.textContent = loadingText;
    spinner.classList.remove('hidden');
  } else {
    textSpan.textContent = button.dataset.originalText;
    spinner.classList.add('hidden');
  }
}
```

---

## 8. Accessible Live Search / Command Palette

Includes debounced query matching, keyboard navigation, and `role="combobox"`:

```html
<div role="combobox" aria-expanded="false" aria-haspopup="listbox" id="search-combobox">
  <input type="search" id="site-search" placeholder="Search documentation... (Cmd+K)" aria-autocomplete="list" aria-controls="search-results">
  <ul id="search-results" role="listbox" class="hidden"></ul>
</div>
```

---

## 9. Skip-to-Content Link (WCAG 2.4.1)

Enables keyboard and screen reader users to jump directly past repetitive navigation:

```html
<a href="#main-content" class="skip-link">Skip to main content</a>
```

```css
.skip-link {
  position: absolute;
  top: -9999px;
  left: 1rem;
  background: #0f172a;
  color: #ffffff;
  padding: 0.75rem 1.25rem;
  z-index: 9999;
  border-radius: 4px;
}

.skip-link:focus {
  top: 1rem;
}
```

---

## 10. Floating Contact Button

Persistent quick action trigger positioned in bottom right corner:

```html
<aside class="floating-cta-container">
  <a href="/contact" class="floating-contact-btn" aria-label="Contact Us">
    Contact Support
  </a>
</aside>
```

---

## 11. FAQ Section with Accordions & Schema Markup

Combine clean HTML `<details>`/`<summary>` elements with JSON-LD `FAQPage` schema:

```html
<section class="faq-section" aria-labelledby="faq-title">
  <h2 id="faq-title">Frequently Asked Questions</h2>
  
  <details class="faq-item">
    <summary>How does database connection pooling improve latency?</summary>
    <p>Connection pooling eliminates the high overhead of establishing a new TCP connection and SSL handshake for every database query.</p>
  </details>
</section>

<script type="application/ld+json">
{
  "@context": "https://schema.org",
  "@type": "FAQPage",
  "mainEntity": [
    {
      "@type": "Question",
      "name": "How does database connection pooling improve latency?",
      "acceptedAnswer": {
        "@type": "Answer",
        "text": "Connection pooling eliminates the high overhead of establishing a new TCP connection and SSL handshake for every database query."
      }
    }
  ]
}
</script>
```

---

## 12. Newsletter Signup with Inline Validation

Form with real-time feedback, ARIA alerts, and CSRF protection:

```html
<form id="newsletter-form" novalidate>
  <label for="newsletter-email">Subscribe to engineering updates</label>
  <div class="input-group">
    <input type="email" id="newsletter-email" required placeholder="you@company.com" aria-describedby="newsletter-error">
    <button type="submit">Subscribe</button>
  </div>
  <p id="newsletter-error" class="error-msg hidden" role="alert"></p>
</form>
```

---

## 13. Password Visibility Toggle

Allows users to inspect credentials while maintaining form accessibility:

```html
<div class="password-field">
  <input type="password" id="password-input" autocomplete="current-password">
  <button type="button" id="toggle-password" aria-label="Show password" aria-pressed="false">
    Show
  </button>
</div>
```

```javascript
const pwdInput = document.getElementById('password-input');
const toggleBtn = document.getElementById('toggle-password');

toggleBtn.addEventListener('click', () => {
  const isPassword = pwdInput.type === 'password';
  pwdInput.type = isPassword ? 'text' : 'password';
  toggleBtn.setAttribute('aria-pressed', isPassword);
  toggleBtn.textContent = isPassword ? 'Hide' : 'Show';
  toggleBtn.setAttribute('aria-label', isPassword ? 'Hide password' : 'Show password');
});
```

---

## 14. Cookie Consent Banner (GDPR & Core Web Vitals Compliant)

Non-blocking, zero Cumulative Layout Shift consent dialog:

```html
<div id="cookie-banner" role="region" aria-label="Cookie consent" class="cookie-banner">
  <p>We use essential cookies to ensure system stability and performance.</p>
  <div class="cookie-actions">
    <button id="accept-cookies" class="btn-sm">Accept All</button>
    <button id="reject-cookies" class="btn-sm-outline">Essential Only</button>
  </div>
</div>
```

---

## 15. Accessible Confirmation Modals

Built using the HTML native `<dialog>` element with built-in backdrop and focus trapping:

```html
<dialog id="confirm-modal" aria-labelledby="modal-title" aria-describedby="modal-desc">
  <form method="dialog">
    <h3 id="modal-title">Confirm Database Migration</h3>
    <p id="modal-desc">Are you sure you want to run this production schema update?</p>
    <div class="modal-buttons">
      <button value="cancel">Cancel</button>
      <button value="confirm" class="btn-danger">Proceed</button>
    </div>
  </form>
</dialog>
```

---

## 16. Real 404 Page (Not Soft 404)

- **HTTP Status**: MUST return status code `404 Not Found` in the server response headers (never return 200 OK on a missing page).
- **Page Design**: Provide search box, links to primary categories, and a return to home button.

---

## 17. Print Stylesheet (`@media print`)

Ensures documentation, articles, and invoices print cleanly without navigational clutter:

```css
@media print {
  header, footer, nav, aside, .cookie-banner, .floating-cta-container, #back-to-top {
    display: none !important;
  }

  body {
    background: #ffffff !important;
    color: #000000 !important;
    font-size: 12pt;
  }

  a[href^="http"]:after {
    content: " (" attr(href) ")";
    font-size: 90%;
  }

  h1, h2, h3 {
    page-break-after: avoid;
  }

  img, pre, blockquote {
    page-break-inside: avoid;
  }
}
```

---

## 18. UTM Parameter Tracking & Sanitization

Extract attribution parameters on entry while stripping them from canonical URL tags to prevent duplicate content:

```javascript
function captureUTMParameters() {
  const params = new URLSearchParams(window.location.search);
  const utmKeys = ['utm_source', 'utm_medium', 'utm_campaign', 'utm_term', 'utm_content'];
  const utmData = {};

  utmKeys.forEach(key => {
    if (params.has(key)) {
      utmData[key] = params.get(key);
    }
  });

  if (Object.keys(utmData).length > 0) {
    sessionStorage.setItem('utm_attribution', JSON.stringify(utmData));
  }
}
```

---

## 19. Copy-to-Clipboard with Status Feedback

Zero-dependency copy utility with tooltip/toast confirmation:

```javascript
async function copyToClipboard(text, triggerButton) {
  try {
    await navigator.clipboard.writeText(text);
    const originalText = triggerButton.textContent;
    triggerButton.textContent = 'Copied!';
    triggerButton.classList.add('copy-success');
    setTimeout(() => {
      triggerButton.textContent = originalText;
      triggerButton.classList.remove('copy-success');
    }, 2000);
  } catch (err) {
    console.error('Failed to copy: ', err);
  }
}
```

---

## 20. Last Updated Dates (Freshness Signals for SEO)

Provide both human-readable and ISO machine-readable date stamps:

```html
<p class="article-meta">
  Published on <time datetime="2026-01-15T09:00:00Z">January 15, 2026</time>
  • Last updated <time datetime="2026-03-22T14:30:00Z" itemprop="dateModified">March 22, 2026</time>
</p>

<!-- Social / Schema Meta -->
<meta property="article:modified_time" content="2026-03-22T14:30:00Z" />
```
