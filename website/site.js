/* CampusOne shared chrome for subpages: scrolled header pill, reading
   progress, and the full-screen menu overlay below 1050px. Mirrors the
   behaviour in motion.js on the home page. */
/* Auto version detection: fetches latest release from /api/version and
   updates download links + version badges on every page. */
(() => {
  'use strict';
  const root = document.documentElement, body = document.body;
  const $ = (q, scope = document) => scope.querySelector(q);
  const all = (q, scope = document) => [...scope.querySelectorAll(q)];
  root.classList.add('js');

  const top = $('.top'), toggle = $('.menu'), menu = $('#menu');
  const mainEl = $('main'), footEl = $('footer'), bar = $('#progress');
  let scheduled = false;

  const reducedMotion = matchMedia('(prefers-reduced-motion: reduce)');
  const parallaxEls = all('.mountains, .land').map(el => ({ el, speed: .05 }));

  function update() {
    scheduled = false;
    const y = scrollY;
    body.classList.toggle('scrolled', y > 24);
    if (bar) {
      const max = Math.max(1, root.scrollHeight - innerHeight);
      bar.style.transform = 'scaleX(' + Math.max(0, Math.min(1, y / max)) + ')';
    }
    if (!reducedMotion.matches) {
      const centre = innerHeight / 2;
      parallaxEls.forEach(({ el, speed }) => {
        const r = el.getBoundingClientRect();
        if (r.bottom < -80 || r.top > innerHeight + 80) return;
        const px = Math.max(-42, Math.min(42, (r.top + r.height / 2 - centre) * speed));
        el.style.setProperty('--px', px.toFixed(1) + 'px');
      });
    }
  }
  function request() { if (!scheduled) { scheduled = true; requestAnimationFrame(update); } }
  addEventListener('scroll', request, { passive: true });

  function setMenu(open, restoreFocus = false) {
    if (!toggle || !menu) return;
    body.classList.toggle('open', open);
    toggle.setAttribute('aria-expanded', String(open));
    if (mainEl) mainEl.inert = open;
    if (footEl) footEl.inert = open;
    if (open) $('a', menu).focus({ preventScroll: true });
    else if (restoreFocus) toggle.focus();
  }

  if (toggle && menu && top) {
    toggle.addEventListener('click', () => setMenu(!body.classList.contains('open')));
    top.addEventListener('click', e => { if (e.target.closest('a') && body.classList.contains('open')) setMenu(false); });
    document.addEventListener('keydown', e => {
      if (e.key === 'Escape' && body.classList.contains('open')) setMenu(false, true);
    });
    const wide = matchMedia('(min-width: 1051px)');
    wide.addEventListener('change', e => { if (e.matches && body.classList.contains('open')) setMenu(false); });
  }

  addEventListener('resize', () => {
    request();
    if (body.classList.contains('open') && toggle && toggle.offsetWidth === 0) setMenu(false);
  });
  if (document.fonts) document.fonts.ready.then(request);
  update();

  // ---------- Auto version + download link update ----------
  async function refreshVersion() {
    try {
      const res = await fetch('/api/version?v=' + Date.now(), { cache: 'no-store' });
      if (!res.ok) return;
      const data = await res.json();
      if (data.status !== 'success') return;

      const version = data.version || '';
      const apkUrl = data.apkUrl || '';

      // Update version badges
      all('.app-version').forEach(el => {
        el.textContent = version;
      });

      // Update download links that have data-download-url attribute
      all('a[data-download-url]').forEach(el => {
        if (apkUrl) el.href = apkUrl;
      });

      // Update any link pointing to github releases/latest to use the actual APK URL
      if (apkUrl) {
        all('a[href*="github.com/vibhansh0406/HNBGU_app/releases"]').forEach(el => {
          el.href = apkUrl;
        });
      }
    } catch {
      // Silent fail — version update is non-critical
    }
  }

  // Run once when DOM ready, then every 10 min to catch new releases
  if (document.readyState === 'loading') {
    addEventListener('DOMContentLoaded', refreshVersion);
  } else {
    refreshVersion();
  }
  setInterval(refreshVersion, 10 * 60 * 1000);
})();
