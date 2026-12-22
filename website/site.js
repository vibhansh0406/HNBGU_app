/* CampusOne shared chrome for subpages: scrolled header pill, reading
   progress, and the full-screen menu overlay below 1050px. Mirrors the
   behaviour in motion.js on the home page. */
(() => {
  'use strict';
  const root = document.documentElement, body = document.body;
  const $ = (q, scope = document) => scope.querySelector(q);
  root.classList.add('js');

  const top = $('.top'), toggle = $('.menu'), menu = $('#menu');
  const mainEl = $('main'), footEl = $('footer'), bar = $('#progress');
  let scheduled = false;

  function update() {
    scheduled = false;
    const y = scrollY;
    body.classList.toggle('scrolled', y > 24);
    if (bar) {
      const max = Math.max(1, root.scrollHeight - innerHeight);
      bar.style.transform = 'scaleX(' + Math.max(0, Math.min(1, y / max)) + ')';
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
})();
