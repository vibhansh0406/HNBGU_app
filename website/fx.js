/* CampusOne website — motion layer (fx), rebuilt per emil-design-eng rules:
   every animation has a purpose (feedback / spatial consistency /
   explanation), UI motion stays under 300ms except marketing reveals,
   and everything is off under prefers-reduced-motion. No decorative loops. */
(() => {
  'use strict';
  const reduced = matchMedia('(prefers-reduced-motion: reduce)').matches;
  if (reduced || !('IntersectionObserver' in window)) return;
  document.documentElement.classList.add('fx-on');

  /* ---------- Scroll reveals (enter/exit = ease-out, short) ---------- */
  const revealSel = '#features article, .garwhal, #community article, #download .wrap > *, .faq details, .faq .label, .faq h2, .m-white-card, .m-attendance-card, .m-join-card, .m-stat';
  const revealEls = [...document.querySelectorAll(revealSel)];
  if (revealEls.length) {
    revealEls.forEach((el, i) => {
      el.classList.add('fx-reveal');
      el.style.transitionDelay = ((i % 4) * 45) + 'ms';
    });
    const io = new IntersectionObserver((es) => {
      for (const en of es) {
        if (en.isIntersecting) { en.target.classList.add('fx-in'); io.unobserve(en.target); }
      }
    }, { threshold: 0.12, rootMargin: '0px 0px -8% 0px' });
    revealEls.forEach((el) => io.observe(el));
  }

  /* ---------- Animated counters (explanation: shows real magnitudes) ---------- */
  function animateCount(el) {
    const m = el.textContent.trim().match(/^(\D*)(\d+(?:\.\d+)?)(.*)$/);
    if (!m) return;
    const target = parseFloat(m[2]);
    const dec = (m[2].split('.')[1] || '').length;
    const t0 = performance.now(), dur = 700;
    const tick = (t) => {
      const p = Math.min(1, (t - t0) / dur);
      const e = 1 - Math.pow(1 - p, 3);
      el.textContent = m[1] + (target * e).toFixed(dec) + m[3];
      if (p < 1) requestAnimationFrame(tick);
    };
    requestAnimationFrame(tick);
  }
  const counters = [...document.querySelectorAll('.m-ring strong, .ring strong')];
  if (counters.length) {
    const cio = new IntersectionObserver((es) => {
      for (const en of es) {
        if (en.isIntersecting) { animateCount(en.target); cio.unobserve(en.target); }
      }
    }, { threshold: 0.4 });
    counters.forEach((el) => cio.observe(el));
  }
})();
