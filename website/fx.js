/* CampusOne website — motion layer (fx), rebuilt per emil-design-eng rules:
   every animation has a purpose (feedback / spatial consistency /
   explanation), UI motion stays under 300ms except marketing reveals,
   pointer tilt is spring-integrated (not linear tracking), and everything
   is off under prefers-reduced-motion. No decorative loop effects. */
(() => {
  'use strict';
  const reduced = matchMedia('(prefers-reduced-motion: reduce)').matches;
  if (reduced || !('IntersectionObserver' in window)) return;
  document.documentElement.classList.add('fx-on');

  /* ---------- Spring tilt on the hero phone (desktop, fine pointer) ---------- */
  const stage = document.querySelector('#home .stage');
  const phone = document.querySelector('#home .phone');
  if (stage && phone && matchMedia('(min-width: 961px) and (pointer: fine)').matches) {
    // velocity spring toward target (stiffness/damping per emil-design-eng)
    let tx = 0, ty = 0, cx = 0, cy = 0, vx = 0, vy = 0, raf = null;
    const step = () => {
      raf = null;
      const k = 120, damp = 14, dt = 1 / 60;
      vx += (tx - cx) * k * dt; vx *= Math.exp(-damp * dt * 0.6);
      vy += (ty - cy) * k * dt; vy *= Math.exp(-damp * dt * 0.6);
      cx += vx * dt * 6; cy += vy * dt * 6;
      phone.style.transform = `rotateY(${cx.toFixed(2)}deg) rotateX(${cy.toFixed(2)}deg)`;
      if (Math.abs(tx - cx) > 0.02 || Math.abs(ty - cy) > 0.02 || Math.abs(vx) > 0.02 || Math.abs(vy) > 0.02) {
        raf = requestAnimationFrame(step);
      } else if (tx === 0 && ty === 0) {
        phone.style.transform = '';
      }
    };
    const loop = () => { if (!raf) raf = requestAnimationFrame(step); };
    stage.addEventListener('pointermove', (e) => {
      if (scrollY > innerHeight * 0.55) return; // scroll choreography owns the phone by then
      const r = stage.getBoundingClientRect();
      tx = ((e.clientX - r.left) / r.width - 0.5) * 7;
      ty = -((e.clientY - r.top) / r.height - 0.5) * 5;
      loop();
    });
    stage.addEventListener('pointerleave', () => { tx = 0; ty = 0; loop(); });
  }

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
