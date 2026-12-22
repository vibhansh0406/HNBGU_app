/* CampusOne website — motion layer (fx).
   Canvas aurora + 3D hero tilt (desktop), scroll reveals, animated counters,
   and a self-playing story mode for the mobile feature tabs.
   Everything is skipped under prefers-reduced-motion; content stays fully
   usable if this file fails to load. */
(() => {
  'use strict';
  const reduced = matchMedia('(prefers-reduced-motion: reduce)').matches;
  const desktopMQ = matchMedia('(min-width: 961px) and (pointer: fine)');
  const mobileMQ = matchMedia('(max-width: 760px)');
  if (reduced || !('IntersectionObserver' in window)) return;
  document.documentElement.classList.add('fx-on');

  /* ---------- Brand loader curtain (JS-created, no-JS safe) ---------- */
  try {
    const loader = document.createElement('div');
    loader.id = 'fxLoader';
    loader.setAttribute('aria-hidden', 'true');
    loader.innerHTML = '<div class="fx-loader-mark">CampusOne</div><div class="fx-loader-bar"><i></i></div>';
    document.body.prepend(loader);
    const bar = loader.querySelector('i');
    bar.style.transition = 'width .55s cubic-bezier(.22,1,.36,1)';
    requestAnimationFrame(() => { bar.style.width = '100%'; });
    let loaderDone = false;
    const finishLoader = () => {
      if (loaderDone) return;
      loaderDone = true;
      loader.classList.add('fx-done');
      setTimeout(() => loader.remove(), 700);
    };
    if (document.readyState === 'complete') finishLoader();
    else addEventListener('load', finishLoader, { once: true });
    setTimeout(finishLoader, 1400);
  } catch {}

  /* ---------- Cursor glow follower (desktop fine pointers) ---------- */
  if (matchMedia('(pointer: fine)').matches) {
    const glow = document.createElement('div');
    glow.id = 'fxCursor';
    glow.setAttribute('aria-hidden', 'true');
    document.body.appendChild(glow);
    let gx = innerWidth / 2, gy = innerHeight / 3, tx = gx, ty = gy, shown = false, graf = null;
    const gstep = () => {
      graf = null;
      gx += (tx - gx) * 0.12;
      gy += (ty - gy) * 0.12;
      glow.style.transform = `translate(${gx}px,${gy}px)`;
      if (Math.abs(tx - gx) > 0.5 || Math.abs(ty - gy) > 0.5) graf = requestAnimationFrame(gstep);
    };
    addEventListener('pointermove', (e) => {
      tx = e.clientX; ty = e.clientY;
      if (!shown) { shown = true; glow.style.opacity = '1'; }
      if (!graf) graf = requestAnimationFrame(gstep);
    }, { passive: true });
  }

  /* ---------- Canvas aurora field (desktop hero) ---------- */
  const canvas = document.getElementById('fxCanvas');
  if (canvas && desktopMQ.matches) {
    const ctx = canvas.getContext('2d');
    const dpr = Math.min(window.devicePixelRatio || 1, 1.5);
    let W = 0, H = 0, raf = null, running = false;
    const P = [];
    const COLORS = ['30,99,75', '71,108,120', '185,121,55', '120,180,140'];
    function resize() {
      const r = canvas.parentElement.getBoundingClientRect();
      W = Math.max(1, Math.floor(r.width));
      H = Math.max(1, Math.floor(r.height));
      canvas.width = W * dpr;
      canvas.height = H * dpr;
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
      const n = Math.min(80, Math.max(28, Math.floor(W / 18)));
      P.length = 0;
      for (let i = 0; i < n; i++) {
        P.push({
          x: Math.random() * W, y: Math.random() * H,
          r: 0.8 + Math.random() * 2.1,
          vx: (Math.random() - 0.5) * 0.22, vy: -0.12 - Math.random() * 0.3,
          c: COLORS[(Math.random() * COLORS.length) | 0],
          ph: Math.random() * Math.PI * 2,
        });
      }
    }
    function frame(t) {
      if (!running) return;
      raf = requestAnimationFrame(frame);
      ctx.clearRect(0, 0, W, H);
      // drifting aurora blobs
      const blobs = [
        [W * (0.22 + 0.05 * Math.sin(t / 5200)), H * 0.24, Math.max(W, H) * 0.42, '30,99,75'],
        [W * (0.82 + 0.04 * Math.cos(t / 6400)), H * 0.30, Math.max(W, H) * 0.36, '71,108,120'],
        [W * 0.62, H * (0.86 + 0.03 * Math.sin(t / 4800)), Math.max(W, H) * 0.30, '185,121,55'],
      ];
      ctx.globalCompositeOperation = 'lighter';
      for (const [x, y, rad, c] of blobs) {
        const g = ctx.createRadialGradient(x, y, 0, x, y, rad);
        g.addColorStop(0, `rgba(${c},0.20)`);
        g.addColorStop(1, `rgba(${c},0)`);
        ctx.fillStyle = g;
        ctx.fillRect(x - rad, y - rad, rad * 2, rad * 2);
      }
      ctx.globalCompositeOperation = 'source-over';
      for (const p of P) {
        p.x += p.vx + Math.sin(t / 1600 + p.ph) * 0.12;
        p.y += p.vy;
        if (p.y < -6) { p.y = H + 6; p.x = Math.random() * W; }
        if (p.x < -6) p.x = W + 6;
        if (p.x > W + 6) p.x = -6;
        const tw = 0.45 + 0.55 * (0.5 + 0.5 * Math.sin(t / 900 + p.ph));
        ctx.beginPath();
        ctx.arc(p.x, p.y, p.r, 0, Math.PI * 2);
        ctx.fillStyle = `rgba(${p.c},${(0.55 * tw).toFixed(3)})`;
        ctx.fill();
      }
    }
    function start() { if (!running) { running = true; raf = requestAnimationFrame(frame); } }
    function stop() { running = false; if (raf) cancelAnimationFrame(raf); raf = null; }
    resize();
    new IntersectionObserver((es) => { es[0].isIntersecting ? start() : stop(); }, { threshold: 0.02 }).observe(canvas);
    let rsz;
    addEventListener('resize', () => { clearTimeout(rsz); rsz = setTimeout(resize, 180); });
    document.addEventListener('visibilitychange', () => { document.hidden ? stop() : start(); });
  }

  /* ---------- 3D tilt on the hero phone (desktop, fine pointer) ---------- */
  const stage = document.querySelector('#home .stage');
  const phone = document.querySelector('#home .phone');
  if (stage && phone && desktopMQ.matches) {
    let tx = 0, ty = 0, cx = 0, cy = 0, raf = null;
    const step = () => {
      raf = null;
      cx += (tx - cx) * 0.08;
      cy += (ty - cy) * 0.08;
      phone.style.transform = `rotateY(${cx.toFixed(2)}deg) rotateX(${cy.toFixed(2)}deg)`;
      if (Math.abs(tx - cx) > 0.02 || Math.abs(ty - cy) > 0.02) raf = requestAnimationFrame(step);
      else if (tx === 0 && ty === 0) phone.style.transform = '';
    };
    const loop = () => { if (!raf) raf = requestAnimationFrame(step); };
    stage.addEventListener('pointermove', (e) => {
      if (scrollY > innerHeight * 0.55) return; // motion.js owns the phone by then
      const r = stage.getBoundingClientRect();
      tx = ((e.clientX - r.left) / r.width - 0.5) * 10;
      ty = -((e.clientY - r.top) / r.height - 0.5) * 8;
      loop();
    });
    stage.addEventListener('pointerleave', () => { tx = 0; ty = 0; loop(); });
  }

  /* ---------- Scroll reveals ---------- */
  const revealSel = '#features article, .garwhal, #community article, #download .wrap > *, .faq details, .faq .label, .faq h2';
  const revealEls = [...document.querySelectorAll(revealSel)];
  if (revealEls.length) {
    revealEls.forEach((el, i) => {
      el.classList.add('fx-reveal');
      el.style.transitionDelay = ((i % 4) * 70) + 'ms';
    });
    const io = new IntersectionObserver((es) => {
      for (const en of es) {
        if (en.isIntersecting) { en.target.classList.add('fx-in'); io.unobserve(en.target); }
      }
    }, { threshold: 0.12, rootMargin: '0px 0px -8% 0px' });
    revealEls.forEach((el) => io.observe(el));
  }

  /* ---------- Animated counters ---------- */
  function animateCount(el) {
    const m = el.textContent.trim().match(/^(\D*)(\d+(?:\.\d+)?)(.*)$/);
    if (!m) return;
    const target = parseFloat(m[2]);
    const dec = (m[2].split('.')[1] || '').length;
    const t0 = performance.now(), dur = 1100;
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

  /* ---------- Mobile story autoplay for feature tabs ---------- */
  if (mobileMQ.matches) {
    const btns = [...document.querySelectorAll('[data-m-feature]')];
    const explore = document.getElementById('m-explore');
    if (btns.length && explore) {
      btns.forEach((b) => {
        if (!b.querySelector('.fx-prog')) {
          const s = document.createElement('span');
          s.className = 'fx-prog';
          s.setAttribute('aria-hidden', 'true');
          s.innerHTML = '<b></b>';
          b.appendChild(s);
        }
      });
      let timer = null, visible = false, interacting = false;
      const arm = () => {
        clearTimeout(timer);
        btns.forEach((x) => x.classList.remove('fx-active'));
        const cur = document.querySelector('[data-m-feature][aria-pressed="true"]') || btns[0];
        cur.classList.add('fx-active');
        if (!visible || interacting || document.hidden) return;
        timer = setTimeout(() => {
          const i = btns.indexOf(cur);
          btns[(i + 1) % btns.length].click();
          arm();
        }, 5200);
      };
      new IntersectionObserver((es) => {
        visible = es[0].isIntersecting;
        if (visible) arm(); else clearTimeout(timer);
      }, { threshold: 0.25 }).observe(explore);
      explore.addEventListener('pointerdown', () => { interacting = true; clearTimeout(timer); }, { passive: true });
      explore.addEventListener('pointerup', () => { interacting = false; arm(); }, { passive: true });
      document.addEventListener('visibilitychange', () => { document.hidden ? clearTimeout(timer) : arm(); });
      btns.forEach((b) => b.addEventListener('click', () => setTimeout(arm, 60)));
      arm();
    }
  }
})();
