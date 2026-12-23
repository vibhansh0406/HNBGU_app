/* CampusOne — motion FX layer (website).
   Opt-in micro-interactions, wired to motion-fx.css:
     1  Toggle squash        .lang buttons + .menu (pointer down / keyboard click)
     2  Hold to confirm      final-step submit on /early-access and /app-review
     3  Magnetic button      .btn.primary / .button.primary on fine pointers
     4  Tap pill glide       .lang toggles + library/agenda .options tabs
     5  Skeleton handoff     real media that is still downloading (valley art, large <img>)
     6  Button to progress   submit sheen while the form is aria-busy="true"
     7  Origin-aware menu    #menu opens from the hamburger's bounding rect
     8  Search expand        intentionally skipped: the website has no search
     9  Velocity tilt        .dl-card on fine pointers (one tilt surface per page)
     10 Liquid heart         confirmed receipt on /submitted (decorative, aria-hidden)

   Everything is gated behind html[data-fx="on"], which this file sets only
   after every enhancement initialises and only while prefers-reduced-motion
   does not match. Turning reduced motion on removes the attribute, aborts
   listeners and undoes DOM changes so the page falls back to its base
   behaviour. With JS off or reduced motion, nothing here runs. */
(() => {
  'use strict';

  const root = document.documentElement;
  const body = document.body;
  const $ = (q, scope = document) => scope.querySelector(q);
  const all = (q, scope = document) => [...scope.querySelectorAll(q)];
  const clamp = (v, min, max) => Math.max(min, Math.min(max, v));

  const reduced = matchMedia('(prefers-reduced-motion: reduce)');
  const fine = matchMedia('(hover: hover) and (pointer: fine)');
  const addMQ = (mq, fn) => {
    if (mq.addEventListener) mq.addEventListener('change', fn);
    else if (mq.addListener) mq.addListener(fn);
  };
  const removeMQ = (mq, fn) => {
    if (mq.removeEventListener) mq.removeEventListener('change', fn);
    else if (mq.removeListener) mq.removeListener(fn);
  };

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

  /* ---------- 1 · Toggle squash -------------------------------------- */
  function initToggleSquash() {
    const targets = all('.lang button, .menu');
    if (!targets.length) return;
    const squash = el => {
      if (!active) return;
      el.classList.remove('fx-squash');
      void el.offsetWidth; // restart the keyframes on rapid presses
      el.classList.add('fx-squash');
    };
    targets.forEach(el => {
      listen(el, 'pointerdown', e => {
        if (e.pointerType === 'mouse' && e.button !== 0) return;
        squash(el);
      });
      listen(el, 'click', e => { if (e.detail === 0) squash(el); }); // keyboard / assistive activation
      listen(el, 'animationend', e => {
        if (e.animationName === 'fx-squash') el.classList.remove('fx-squash');
      });
    });
    onCleanup(() => targets.forEach(el => el.classList.remove('fx-squash')));
  }

  /* ---------- 2 · Hold to confirm ------------------------------------ */
  function initHoldConfirm() {
    const mode = body.dataset.page;
    if (mode !== 'join' && mode !== 'review') return;
    const form = $('form.card') || $('main form');
    if (!form) return;
    const btn = $('button[type="submit"]', form);
    const track = $('.track', form);
    if (!btn || !track) return;

    const HOLD_MS = 600;
    const HINT_ID = 'fx-hold-hint';
    const initialDescribedBy = btn.getAttribute('aria-describedby');
    let timer = 0;
    let pointerId = null;
    let startX = 0;
    let startY = 0;
    let holding = false;
    let confirmed = false;
    let pointerIntent = 0;
    let pointerHandled = 0;

    const isFinal = () => {
      const total = track.children.length;
      return total > 0 && Number(body.dataset.currentStep) === total;
    };
    const isBusy = () => form.getAttribute('aria-busy') === 'true';

    const hint = document.createElement('p');
    hint.className = 'fx-hold-hint';
    hint.id = HINT_ID;
    const hintEn = document.createElement('span');
    hintEn.className = 'fx-hint-en';
    hintEn.textContent = 'Press and hold to submit';
    const hintHi = document.createElement('span');
    hintHi.className = 'fx-hint-hi';
    hintHi.lang = 'hi';
    hintHi.textContent = 'भेजने के लिए दबाकर रखो';
    hint.append(hintEn, hintHi);
    const actions = $('.actions', form);
    if (actions) actions.insertAdjacentElement('afterend', hint);
    else form.appendChild(hint);

    function restoreDescribedBy() {
      if (initialDescribedBy == null) btn.removeAttribute('aria-describedby');
      else btn.setAttribute('aria-describedby', initialDescribedBy);
    }

    function cancel() {
      if (timer) { clearTimeout(timer); timer = 0; }
      holding = false;
      pointerId = null;
      btn.classList.remove('fx-holding');
    }

    function sync() {
      const ready = isFinal() && !isBusy();
      btn.classList.toggle('fx-hold-armed', ready);
      form.classList.toggle('fx-hold-ready', ready);
      if (ready) btn.setAttribute('aria-describedby', HINT_ID);
      else if (btn.getAttribute('aria-describedby') === HINT_ID) restoreDescribedBy();
      if (!ready) cancel();
    }

    function finish() {
      timer = 0;
      if (!holding) return;
      holding = false;
      pointerId = null;
      btn.classList.remove('fx-holding');
      if (!active || !isFinal() || isBusy() || btn.disabled) return;
      confirmed = true;
      // requestSubmit runs the existing forms.js submit handler (validation,
      // busy state, delivery) exactly as a normal submit would.
      if (typeof form.requestSubmit === 'function') form.requestSubmit(btn);
      else form.dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }));
    }

    listen(btn, 'pointerdown', e => {
      if (!active || !isFinal() || isBusy() || btn.disabled) return;
      if (e.pointerType === 'mouse' && e.button !== 0) return;
      if (e.isPrimary === false) return;
      pointerIntent++;
      cancel();
      confirmed = false;
      holding = true;
      pointerId = e.pointerId;
      startX = e.clientX;
      startY = e.clientY;
      try { btn.setPointerCapture(e.pointerId); } catch {}
      btn.classList.add('fx-holding');
      timer = setTimeout(finish, HOLD_MS);
    });

    listen(btn, 'pointermove', e => {
      if (!holding || e.pointerId !== pointerId) return;
      if (Math.abs(e.clientX - startX) > 14 || Math.abs(e.clientY - startY) > 14) cancel();
    });
    listen(btn, 'pointerup', e => { if (e.pointerId === pointerId) cancel(); });
    listen(btn, 'pointercancel', e => { if (e.pointerId === pointerId) cancel(); });
    listen(btn, 'lostpointercapture', () => { if (holding) cancel(); });
    listen(btn, 'contextmenu', e => { if (active && isFinal()) e.preventDefault(); });

    // Real pointer clicks on the final step confirm by holding above, so the
    // click that follows a pointer sequence is swallowed. Keyboard and
    // assistive activation (detail === 0, or a click with no recent pointer
    // press) pass straight through and submit immediately.
    listen(btn, 'click', e => {
      if (!active || !isFinal()) return;
      const fromPointer = e.detail > 0 && pointerIntent !== pointerHandled;
      if (!fromPointer) return;
      pointerHandled = pointerIntent;
      e.preventDefault();
      e.stopImmediatePropagation();
      confirmed = false;
      cancel();
    }, true);

    observe(new MutationObserver(sync), body, { attributes: true, attributeFilter: ['data-current-step'] });
    observe(new MutationObserver(sync), form, { attributes: true, attributeFilter: ['aria-busy'] });
    sync();
    onCleanup(() => {
      cancel();
      btn.classList.remove('fx-hold-armed', 'fx-holding');
      form.classList.remove('fx-hold-ready');
      restoreDescribedBy();
      hint.remove();
    });
  }

  /* ---------- 3 · Magnetic button ------------------------------------ */
  function initMagnetic() {
    const list = all('.btn.primary, .button.primary');
    if (!list.length) return;
    const MAX = 5;
    const bases = new WeakMap();

    const reset = el => {
      bases.delete(el);
      el.classList.remove('fx-magnet-live');
      el.style.removeProperty('--fx-mx');
      el.style.removeProperty('--fx-my');
    };
    const applyFine = () => list.forEach(el => {
      el.classList.toggle('fx-magnetic', fine.matches);
      if (!fine.matches) reset(el);
    });
    applyFine();
    const onFineChange = () => { if (active) applyFine(); };
    addMQ(fine, onFineChange);

    list.forEach(el => {
      listen(el, 'pointerenter', e => {
        if (!active || !fine.matches || e.pointerType === 'touch') return;
        bases.set(el, el.getBoundingClientRect());
        el.classList.add('fx-magnet-live');
      });
      listen(el, 'pointermove', e => {
        if (!active || !fine.matches || e.pointerType === 'touch') return;
        const r = bases.get(el) || el.getBoundingClientRect();
        if (!r.width || !r.height) return;
        const nx = clamp((e.clientX - (r.left + r.width / 2)) / (r.width / 2), -1, 1);
        const ny = clamp((e.clientY - (r.top + r.height / 2)) / (r.height / 2), -1, 1);
        let dx = nx * MAX;
        let dy = ny * MAX * .72;
        const len = Math.hypot(dx, dy);
        if (len > MAX) { dx = dx / len * MAX; dy = dy / len * MAX; }
        el.style.setProperty('--fx-mx', dx.toFixed(2) + 'px');
        el.style.setProperty('--fx-my', dy.toFixed(2) + 'px');
        el.classList.add('fx-magnet-live');
      });
      listen(el, 'pointerleave', () => reset(el));
      listen(el, 'pointercancel', () => reset(el));
      listen(el, 'blur', () => reset(el));
    });

    onCleanup(() => {
      removeMQ(fine, onFineChange);
      list.forEach(el => {
        reset(el);
        el.classList.remove('fx-magnetic');
      });
    });
  }

  /* ---------- 4 · Tap pill glide ------------------------------------- */
  function initPills() {
    const hosts = [
      ...all('.lang'),
      ...all('.library .options, .agenda .options').filter(el => el.querySelector('button[aria-pressed]'))
    ];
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

  /* ---------- 5 · Skeleton handoff ----------------------------------- */
  function initSkeletons() {
    const IMG_MIN = 220; // px: skip small/inline assets such as the 132px QR SVG

    // Large raster <img> elements that have not finished loading yet.
    const imgs = all('img').filter(img => {
      const src = img.currentSrc || img.getAttribute('src') || '';
      if (!src || /^data:/i.test(src) || /\.svg(?:[?#]|$)/i.test(src)) return false;
      const w = img.naturalWidth || img.width || Number(img.getAttribute('width')) || 0;
      const h = img.naturalHeight || img.height || Number(img.getAttribute('height')) || 0;
      return Math.max(w, h) >= IMG_MIN && !img.complete;
    });
    imgs.forEach(img => {
      img.classList.add('fx-skel');
      const done = ok => {
        img.classList.remove('fx-skel');
        if (ok) img.classList.add('fx-skel-done');
      };
      listen(img, 'load', () => done(true), { once: true });
      listen(img, 'error', () => done(false), { once: true });
    });

    // Real CSS background art (valley.webp) on known art layers. One probe per
    // URL; if the image is already complete, no skeleton is ever added.
    const probes = new Map();
    const bgEls = all('.mountains, .land, .not-found-art').filter(el =>
      /url\(/i.test(getComputedStyle(el).backgroundImage));

    bgEls.forEach(el => {
      const match = getComputedStyle(el).backgroundImage.match(/url\((["']?)(.*?)\1\)/i);
      if (!match || !match[2]) return;
      let url;
      try { url = new URL(match[2], document.baseURI).href; } catch { return; }

      let probe = probes.get(url);
      if (!probe) {
        probe = { img: new Image(), state: 'loading', els: new Set() };
        probes.set(url, probe);
        const finish = ok => {
          if (probe.state !== 'loading') return;
          probe.state = ok ? 'loaded' : 'error';
          probe.els.forEach(node => {
            node.classList.remove('fx-skel');
            // .fx-skel-done keeps the same ::before overlay and fades it out.
            if (ok) node.classList.add('fx-skel-done');
          });
          probe.els.clear();
        };
        listen(probe.img, 'load', () => finish(true));
        listen(probe.img, 'error', () => finish(false));
        probe.img.src = url;
        if (probe.img.complete) finish(probe.img.naturalWidth > 0);
      }

      if (probe.state === 'loading') {
        probe.els.add(el);
        el.classList.add('fx-skel');
      }
    });

    onCleanup(() => {
      imgs.forEach(img => img.classList.remove('fx-skel', 'fx-skel-done'));
      bgEls.forEach(el => el.classList.remove('fx-skel', 'fx-skel-done'));
      probes.forEach(probe => probe.els.clear());
      probes.clear();
    });
  }

  /* ---------- 6 · Button to progress --------------------------------- */
  function initBusyProgress() {
    const form = $('form.card') || $('main form');
    if (!form) return;
    const btn = $('button[type="submit"]', form);
    if (!btn) return;
    const sync = () => {
      if (!active) return;
      btn.classList.toggle('fx-progress', form.getAttribute('aria-busy') === 'true');
    };
    observe(new MutationObserver(sync), form, { attributes: true, attributeFilter: ['aria-busy'] });
    sync();
    onCleanup(() => btn.classList.remove('fx-progress'));
  }

  /* ---------- 7 · Origin-aware menu ---------------------------------- */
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

  /* ---------- 9 · Velocity tilt -------------------------------------- */
  function initTilt() {
    const cards = all('.dl-card');
    if (!cards.length) return;
    const MAX = 4;      // degrees
    const GAIN = 1.15;  // degrees per px/ms of pointer velocity
    const states = new Map();

    const stateOf = card => {
      let s = states.get(card);
      if (!s) {
        s = { raf: 0, tx: 0, ty: 0, cx: 0, cy: 0, lastT: 0, lastX: 0, lastY: 0, lastMove: 0 };
        states.set(card, s);
      }
      return s;
    };
    const paint = (card, s) => {
      card.style.setProperty('--fx-rx', s.cy.toFixed(2) + 'deg');
      card.style.setProperty('--fx-ry', s.cx.toFixed(2) + 'deg');
    };
    const reset = card => {
      const s = stateOf(card);
      if (s.raf) { cancelAnimationFrame(s.raf); s.raf = 0; }
      s.tx = s.ty = s.cx = s.cy = 0;
      s.lastT = 0;
      card.classList.remove('fx-tilt-live');
      card.style.setProperty('--fx-rx', '0deg');
      card.style.setProperty('--fx-ry', '0deg');
    };

    const tick = (card, now) => {
      const s = stateOf(card);
      s.raf = 0;
      if (!active || !fine.matches) { reset(card); return; }
      // No new pointer samples: bleed velocity off, then settle to flat.
      if (now - s.lastMove > 90) { s.tx *= .8; s.ty *= .8; }
      s.cx += (s.tx - s.cx) * .24;
      s.cy += (s.ty - s.cy) * .24;
      paint(card, s);
      const calm = Math.abs(s.tx) < .01 && Math.abs(s.ty) < .01 &&
        Math.abs(s.cx) < .01 && Math.abs(s.cy) < .01;
      if (calm) {
        s.tx = s.ty = s.cx = s.cy = 0;
        paint(card, s);
        card.classList.remove('fx-tilt-live');
      } else {
        s.raf = requestAnimationFrame(t => tick(card, t));
      }
    };

    const applyFine = () => cards.forEach(card => {
      card.classList.toggle('fx-tilt', fine.matches);
      if (!fine.matches) reset(card);
    });
    applyFine();
    const onFineChange = () => { if (active) applyFine(); };
    addMQ(fine, onFineChange);

    cards.forEach(card => {
      const s = stateOf(card);
      listen(card, 'pointerenter', e => {
        if (e.pointerType === 'touch' || !fine.matches) return;
        s.lastT = 0;
      });
      listen(card, 'pointermove', e => {
        if (!active || !fine.matches || e.pointerType === 'touch') return;
        const now = performance.now();
        if (s.lastT) {
          const dt = Math.max(8, now - s.lastT);
          const vx = (e.clientX - s.lastX) / dt; // px per ms
          const vy = (e.clientY - s.lastY) / dt;
          s.tx = clamp(vx * GAIN, -MAX, MAX);   // rotateY follows horizontal velocity
          s.ty = clamp(-vy * GAIN, -MAX, MAX);  // rotateX opposes vertical velocity
          s.lastMove = now;
          card.classList.add('fx-tilt-live');
          if (!s.raf) s.raf = requestAnimationFrame(t => tick(card, t));
        }
        s.lastT = now;
        s.lastX = e.clientX;
        s.lastY = e.clientY;
      });
      listen(card, 'pointerleave', () => reset(card));
      listen(card, 'pointercancel', () => reset(card));
    });

    onCleanup(() => {
      removeMQ(fine, onFineChange);
      cards.forEach(card => {
        reset(card);
        card.classList.remove('fx-tilt', 'fx-tilt-live');
        card.style.removeProperty('--fx-rx');
        card.style.removeProperty('--fx-ry');
      });
      states.clear();
    });
  }

  /* ---------- 10 · Liquid heart -------------------------------------- */
  function initHeart() {
    const receipt = $('#receipt');
    if (!receipt) return;
    let heart = null;

    const remove = () => {
      if (heart) { heart.remove(); heart = null; }
    };
    const sync = () => {
      if (!active) return;
      const confirmed = receipt.dataset.state === 'confirmed';
      if (confirmed && !heart) {
        heart = document.createElement('div');
        heart.className = 'fx-heart';
        heart.setAttribute('aria-hidden', 'true');
        const liquid = document.createElement('i');
        liquid.className = 'fx-heart-liquid';
        heart.appendChild(liquid);
        const anchor = $('p', receipt);
        if (anchor) anchor.insertAdjacentElement('afterend', heart);
        else receipt.appendChild(heart);
        void heart.offsetWidth; // paint the empty heart, then let the fill play
        heart.classList.add('fx-heart-on');
      } else if (!confirmed && heart) {
        remove();
      }
    };

    observe(new MutationObserver(sync), receipt, { attributes: true, attributeFilter: ['data-state'] });
    sync();
    onCleanup(remove);
  }

  /* ---------- Lifecycle ---------------------------------------------- */
  // Unslop: ship only the two effects that fit the calm Evergreen character.
  // Tap-pill glide and the origin-aware mobile menu. The squash, hold-to-confirm,
  // magnetic CTA, skeleton drift, busy sheen, velocity tilt and liquid heart are
  // intentionally not initialised: they add motion the product does not need.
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
      root.dataset.fx = 'on'; // only after every enhancement initialised cleanly
    } catch (err) {
      disable();
    }
  }

  function disable() {
    active = false;
    root.removeAttribute('data-fx');
    if (ac) {
      try { ac.abort(); } catch {}
      ac = null;
    }
    observers.forEach(observer => {
      try { observer.disconnect(); } catch {}
    });
    observers = [];
    cleanups.reverse().forEach(fn => {
      try { fn(); } catch {}
    });
    cleanups = [];
  }

  const onReducedChange = () => {
    if (reduced.matches) disable();
    else enable();
  };
  addMQ(reduced, onReducedChange);

  const start = () => {
    if (reduced.matches) return;
    enable();
  };
  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', start, { once: true });
  } else {
    start();
  }
})();
