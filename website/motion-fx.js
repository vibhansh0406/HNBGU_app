/* CampusOne - motion FX layer (website).
   Only the two effects that fit the calm Evergreen character ship:
   the tap-pill glide (.lang + demo tabs) and the origin-aware mobile
   menu. The earlier squash / hold-confirm / magnetic / skeleton /
   busy-sheen / tilt / heart experiments were removed as dead code.
   Gated behind html[data-fx="on"], set only after init succeeds and
   only while prefers-reduced-motion does not match. */
(() => {
  'use strict';

  const root = document.documentElement;
  const body = document.body;
  const $ = (q, scope = document) => scope.querySelector(q);
  const all = (q, scope = document) => [...scope.querySelectorAll(q)];

  const reduced = matchMedia('(prefers-reduced-motion: reduce)');
  const addMQ = (mq, fn) => { if (mq.addEventListener) mq.addEventListener('change', fn); else if (mq.addListener) mq.addListener(fn); };
  const removeMQ = (mq, fn) => { if (mq.removeEventListener) mq.removeEventListener('change', fn); else if (mq.removeListener) mq.removeListener(fn); };

  let active = false;
  let ac = null;
  let observers = [];
  let cleanups = [];

  function listen(target, type, handler, opts = {}) {
    target.addEventListener(type, handler, Object.assign({}, opts, { signal: ac.signal }));
  }
  function observe(observer, target, options) {
    observer.observe(target, options);
    observers.push(observer);
    return observer;
  }
  function onCleanup(fn) { cleanups.push(fn); }

  /* ---------- 1 · Tap pill glide ------------------------------------- */
  function initPills() {
    const hosts = all('.lang');
    if (!hosts.length) return;

    const entries = new Map(); // host -> { pill, baseW, baseH }

    function activeButton(host) {
      return host.querySelector('button[aria-pressed="true"]') || host.querySelector('button');
    }

    // snap=true: reset the pill's base box to the active button without a
    // transition (init, resize, font load). snap=false: glide with transform.
    function layoutHost(host, snap) {
      const entry = entries.get(host);
      if (!entry) return;
      const pill = entry.pill;
      const btn = activeButton(host);
      if (!btn) { pill.style.display = 'none'; return; }
      const hr = host.getBoundingClientRect();
      const br = btn.getBoundingClientRect();
      if (!br.width || !br.height || !hr.width) { pill.style.display = 'none'; return; }
      const hs = getComputedStyle(host);
      const bs = getComputedStyle(btn);
      const x = br.left - hr.left - (parseFloat(hs.borderLeftWidth) || 0);
      const y = br.top - hr.top - (parseFloat(hs.borderTopWidth) || 0);

      if (snap || !entry.baseW || !entry.baseH) {
        entry.baseW = br.width;
        entry.baseH = br.height;
        if (snap) pill.classList.add('fx-pill-snap');
        pill.style.width = br.width + 'px';
        pill.style.height = br.height + 'px';
        pill.style.setProperty('--fx-pill-r', bs.borderTopLeftRadius || '999px');
        pill.style.setProperty('--fx-pill-x', x.toFixed(2) + 'px');
        pill.style.setProperty('--fx-pill-y', y.toFixed(2) + 'px');
        pill.style.setProperty('--fx-pill-sx', '1');
        pill.style.setProperty('--fx-pill-sy', '1');
        pill.style.display = '';
        if (snap) {
          void pill.offsetWidth; // commit the snapped state before re-enabling transitions
          requestAnimationFrame(() => pill.classList.remove('fx-pill-snap'));
        }
        return;
      }

      pill.style.setProperty('--fx-pill-x', x.toFixed(2) + 'px');
      pill.style.setProperty('--fx-pill-y', y.toFixed(2) + 'px');
      pill.style.setProperty('--fx-pill-sx', (br.width / entry.baseW).toFixed(4));
      pill.style.setProperty('--fx-pill-sy', (br.height / entry.baseH).toFixed(4));
      pill.style.display = '';
    }

    hosts.forEach(host => {
      if (host.querySelector(':scope > .fx-pill')) return;
      const pill = document.createElement('span');
      pill.className = 'fx-pill';
      pill.setAttribute('aria-hidden', 'true');
      host.prepend(pill);
      host.classList.add('fx-pill-host');
      entries.set(host, { pill, baseW: 0, baseH: 0 });

      // aria-pressed changes (language toggle, tab selection) glide.
      observe(new MutationObserver(() => { if (active) layoutHost(host, false); }),
        host, { attributes: true, subtree: true, attributeFilter: ['aria-pressed'] });
      // Box changes (viewport resize, font swap, language swap that rewraps
      // or resizes a label, visibility toggle) snap instead of gliding.
      const ro = new ResizeObserver(() => { if (active) layoutHost(host, true); });
      ro.observe(host);
      all('button', host).forEach(btn => ro.observe(btn));
      observers.push(ro);

      layoutHost(host, true);
    });

    const relayoutAll = () => {
      if (!active) return;
      hosts.forEach(host => layoutHost(host, true));
    };
    listen(window, 'resize', relayoutAll);
    listen(window, 'orientationchange', relayoutAll);
    if (document.fonts) {
      if (document.fonts.ready && typeof document.fonts.ready.then === 'function') {
        document.fonts.ready.then(() => { if (active) relayoutAll(); });
      }
      if (typeof document.fonts.addEventListener === 'function') {
        listen(document.fonts, 'loadingdone', relayoutAll);
      }
    }

    onCleanup(() => {
      entries.forEach((entry, host) => {
        entry.pill.remove();
        host.classList.remove('fx-pill-host');
      });
      entries.clear();
    });
  }

  /* ---------- 2 · Origin-aware menu ---------------------------------- */
  function initMenuOrigin() {
    const toggle = $('.menu');
    const menu = $('#menu');
    if (!toggle || !menu) return;

    let wasOpen = body.classList.contains('open');

    const close = () => menu.classList.remove('fx-origin-in');
    const place = () => {
      if (!active || !body.classList.contains('open') || toggle.offsetWidth === 0) { close(); return; }
      const mr = menu.getBoundingClientRect();
      const tr = toggle.getBoundingClientRect();
      if (!mr.width || !mr.height) { close(); return; }
      const ox = tr.left + tr.width / 2 - mr.left;
      const oy = tr.top + tr.height / 2 - mr.top;
      menu.style.setProperty('--fx-ox', ox.toFixed(1) + 'px');
      menu.style.setProperty('--fx-oy', oy.toFixed(1) + 'px');
      menu.classList.remove('fx-origin-in');
      void menu.offsetWidth;
      menu.classList.add('fx-origin-in');
    };

    // site.js / motion.js add body.open in their own click handlers. Watching
    // body's class catches every open and close path (toggle, Escape, resize,
    // link click) and runs before the browser paints the open state.
    observe(new MutationObserver(() => {
      const isOpen = body.classList.contains('open');
      if (isOpen && !wasOpen) { wasOpen = true; place(); }
      else if (!isOpen && wasOpen) { wasOpen = false; close(); }
    }), body, { attributes: true, attributeFilter: ['class'] });

    listen(menu, 'animationend', e => {
      if (e.animationName === 'fx-menu-in') menu.classList.remove('fx-origin-in');
    });

    if (wasOpen) place();

    onCleanup(() => {
      close();
      menu.style.removeProperty('--fx-ox');
      menu.style.removeProperty('--fx-oy');
    });
  }

  function init() {
    initPills();
    initMenuOrigin();
  }

  function enable() {
    if (active || reduced.matches) return;
    active = true;
    ac = new AbortController();
    observers = [];
    cleanups = [];
    try {
      init();
      root.dataset.fx = 'on';
    } catch (err) {
      disable();
    }
  }

  function disable() {
    active = false;
    root.removeAttribute('data-fx');
    if (ac) { try { ac.abort(); } catch {} ac = null; }
    observers.forEach(observer => { try { observer.disconnect(); } catch {} });
    observers = [];
    cleanups.reverse().forEach(fn => { try { fn(); } catch {} });
    cleanups = [];
  }

  const onReducedChange = () => { if (reduced.matches) disable(); else enable(); };
  addMQ(reduced, onReducedChange);

  const start = () => { if (!reduced.matches) enable(); };
  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', start, { once: true });
  } else {
    start();
  }
})();
