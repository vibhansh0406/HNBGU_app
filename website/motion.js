/* CampusOne website — behaviour for the single editorial page.
   One responsive document at every width: language toggle (persisted in
   localStorage), menu overlay below 1050px, scrolled header pill, reading
   progress, active nav link, chapter highlight, scroll reveals, pointer
   drift on the hero valley and scroll-linked depth — all motion shares
   style.css tokens and one rAF-throttled scroll loop. No idle loops. */
(() => {
  'use strict';
  const root = document.documentElement, body = document.body;
  const $ = (q, scope = document) => scope.querySelector(q);
  const all = (q, scope = document) => [...scope.querySelectorAll(q)];
  const clamp = x => Math.max(0, Math.min(1, x));
  const get = key => { try { return localStorage.getItem(key); } catch { return null; } };
  const save = (key, value) => { try { localStorage.setItem(key, value); } catch {} };

  root.classList.add('js');

  /* ---------- Language ---------- */
  const words = all('[data-hi]');
  words.forEach(el => { el.dataset.en = el.textContent; });
  const titles = {
    en: 'CampusOne — Notices, attendance and timetable for HNBGU students',
    hi: 'CampusOne — HNBGU के लिए नोटिस, अटेंडेंस और टाइमटेबल'
  };
  let currentLang = get('co-lang') === 'hi' ? 'hi' : 'en';
  function language(lang, persist = true) {
    currentLang = lang === 'hi' ? 'hi' : 'en';
    root.lang = currentLang;
    words.forEach(el => { el.textContent = el.dataset[currentLang]; });
    all('.lang button').forEach(el => el.setAttribute('aria-pressed', String(el.lang === currentLang)));
    document.title = titles[currentLang];
    if (persist) save('co-lang', currentLang);
  }
  language(currentLang, false);
  all('.lang button').forEach(el => el.addEventListener('click', () => language(el.lang)));

  /* ---------- Menu overlay (below 1050px) ---------- */
  const toggle = $('.menu'), top = $('.top'), menuNav = $('#menu'), mainEl = $('main'), footEl = $('footer');
  function setMenu(open, restoreFocus = false) {
    body.classList.toggle('open', open);
    toggle.setAttribute('aria-expanded', String(open));
    mainEl.inert = footEl.inert = open;
    if (open) $('a', menuNav).focus({ preventScroll: true });
    else if (restoreFocus) toggle.focus();
  }
  toggle.addEventListener('click', () => setMenu(!body.classList.contains('open')));
  top.addEventListener('click', e => { if (e.target.closest('a') && body.classList.contains('open')) setMenu(false); });
  document.addEventListener('keydown', e => {
    if (e.key === 'Escape' && body.classList.contains('open')) setMenu(false, true);
  });
  const wide = matchMedia('(min-width: 1051px)');
  wide.addEventListener('change', e => { if (e.matches && body.classList.contains('open')) setMenu(false); });

  const reducedMotion = matchMedia('(prefers-reduced-motion: reduce)');

  /* ---------- Hero depth: pointer drift on the valley, scroll ease on the copy ---------- */
  const stage = $('.stage');
  const copyEl = $('.copy');
  const finePointer = matchMedia('(hover: hover) and (pointer: fine)');
  let pointerFrame = false, pointerX = 0, pointerY = 0;
  function clearPointer() {
    if (!stage) return;
    stage.style.removeProperty('--mx');
    stage.style.removeProperty('--my');
  }
  function paintPointer() {
    pointerFrame = false;
    if (!stage || reducedMotion.matches || !finePointer.matches) return;
    const r = stage.getBoundingClientRect();
    if (!r.width || !r.height) return;
    const nx = Math.max(-1, Math.min(1, (pointerX - r.left) / r.width * 2 - 1));
    const ny = Math.max(-1, Math.min(1, (pointerY - r.top) / r.height * 2 - 1));
    stage.style.setProperty('--mx', (nx * -12).toFixed(1) + 'px');
    stage.style.setProperty('--my', (ny * -8).toFixed(1) + 'px');
  }
  if (stage) {
    stage.addEventListener('pointermove', e => {
      if (e.pointerType === 'touch') return;
      pointerX = e.clientX;
      pointerY = e.clientY;
      if (!pointerFrame) { pointerFrame = true; requestAnimationFrame(paintPointer); }
    }, { passive: true });
    stage.addEventListener('pointerleave', clearPointer, { passive: true });
    stage.addEventListener('pointercancel', clearPointer, { passive: true });
  }

  /* ---------- Scroll reveal (transform/opacity, one-shot) ---------- */
  const revealEls = all('[data-reveal]');
  function revealNow(el) {
    el.classList.add('is-in');
    // Drop the hook once the entrance settles so hover transitions own the
    // element again (longest stagger 210ms + 600ms reveal).
    setTimeout(() => el.removeAttribute('data-reveal'), 850);
  }
  if (reducedMotion.matches || !('IntersectionObserver' in window)) {
    revealEls.forEach(revealNow);
  } else {
    const revealIO = new IntersectionObserver(entries => {
      entries.forEach(entry => {
        if (!entry.isIntersecting) return;
        revealIO.unobserve(entry.target);
        revealNow(entry.target);
      });
    }, { threshold: .12, rootMargin: '0px 0px -8% 0px' });
    revealEls.forEach(el => revealIO.observe(el));
    // Safety: never leave content hidden if the observer stalls.
    setTimeout(() => revealEls.forEach(el => { if (el.hasAttribute('data-reveal')) revealNow(el); }), 3500);
  }

  /* ---------- Campus day chapters: the active row follows the viewport centre ---------- */
  const dayList = $('#experience .day-list');
  const dayItems = dayList ? all('.day-item', dayList) : [];
  if (dayList && dayItems.length && 'IntersectionObserver' in window) {
    const setChapter = item => dayItems.forEach(el => el.classList.toggle('is-active', el === item));
    dayList.classList.add('chapters-ready');
    setChapter(dayItems[0]);
    const chapterIO = new IntersectionObserver(entries => {
      entries.forEach(entry => { if (entry.isIntersecting) setChapter(entry.target); });
    }, { rootMargin: '-44% 0px -44% 0px', threshold: 0 });
    dayItems.forEach(el => chapterIO.observe(el));
  }

  /* ---------- Header pill, progress bar, active nav link ---------- */
  const mark = $('#progress');
  const parallaxEls = [
    { el: $('.mountains'), speed: .055 },
    { el: $('.land'), speed: .07 },
    { el: $('.sun'), speed: -.045 },
    { el: $('#download > .mark'), speed: .05 }
  ].filter(x => x.el);
  const navLinks = all('#menu a[href^="#"]');
  let scheduled = false;
  function update() {
    scheduled = false;
    const y = scrollY;
    body.classList.toggle('scrolled', y > 24);
    const max = Math.max(1, root.scrollHeight - innerHeight);
    mark.style.transform = 'scaleX(' + clamp(y / max) + ')';
    const line = innerHeight * .34;
    let current = -1;
    navLinks.forEach((a, i) => {
      const section = $(a.hash);
      if (!section) return;
      const r = section.getBoundingClientRect();
      if (r.top <= line && r.bottom > line) current = i;
    });
    navLinks.forEach((a, i) => a.classList.toggle('active', i === current));
    if (!reducedMotion.matches) {
      if (copyEl) {
        const shift = Math.max(-48, Math.min(0, -y * .07));
        copyEl.style.setProperty('--copy-y', shift.toFixed(1) + 'px');
      }
      const centre = innerHeight / 2;
      parallaxEls.forEach(({ el, speed }) => {
        const r = el.getBoundingClientRect();
        if (r.bottom < -80 || r.top > innerHeight + 80) return;
        const offset = (r.top + r.height / 2 - centre) * speed;
        const px = clamp(offset, -42, 42);
        el.style.setProperty('--px', px.toFixed(1) + 'px');
      });
    }
  }
  function request() { if (!scheduled) { scheduled = true; requestAnimationFrame(update); } }
  addEventListener('scroll', request, { passive: true });
  addEventListener('resize', () => {
    request();
    if (body.classList.contains('open') && toggle.offsetWidth === 0) setMenu(false);
  });
  reducedMotion.addEventListener('change', () => {
    if (reducedMotion.matches) {
      parallaxEls.forEach(({ el }) => el.style.removeProperty('--px'));
      if (copyEl) copyEl.style.removeProperty('--copy-y');
      clearPointer();
    } else {
      request();
    }
  });

  document.fonts.ready.then(request);
  update();

  /* ---------- Auto version + download link update ---------- */
  async function refreshVersion() {
    try {
      const res = await fetch('/api/version?v=3', { cache: 'no-store' });
      if (!res.ok) return;
      const data = await res.json();
      if (data.status !== 'success') return;

      const version = data.version || '';
      const apkUrl = data.apkUrl || '';

      if (!/^v\d+\.\d+\.\d+$/.test(version)) return;
      const release = 'https://github.com/vibhansh0406/HNBGU_app/releases/';
      if (apkUrl !== release + 'download/' + version + '/CampusOne-' + version + '.apk') return;
      all('.app-version').forEach(el => { el.textContent = version; });
      if (apkUrl) {
        all('a[data-download-url]').forEach(el => { el.href = apkUrl; });
        all('a[data-release-page]').forEach(el => { el.href = release + 'tag/' + version; });
      }
    } catch {}
  }

  if (document.readyState === 'loading') {
    addEventListener('DOMContentLoaded', refreshVersion);
  } else {
    refreshVersion();
  }
  setInterval(refreshVersion, 10 * 60 * 1000);
})();
