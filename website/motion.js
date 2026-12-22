/* CampusOne website — desktop behaviour for the editorial page.
   Scope: language toggle (shared with the mobile experience through
   localStorage and the campus:language event), tablet menu overlay,
   scrolled header pill + progress bar + active nav link, and the three
   sample-data demos. No timelines, no idle loops, no phone choreography. */
(() => {
  'use strict';
  const phoneMode = matchMedia('(max-width:700px), (max-width:960px) and (max-height:540px) and (orientation:landscape)');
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
    all('.lang button').forEach(el => el.setAttribute('aria-pressed', String(el.lang === currentLang)));
    if (!phoneMode.matches) {
      root.lang = currentLang;
      words.forEach(el => { el.textContent = el.dataset[currentLang]; });
      document.title = titles[currentLang];
    }
    if (persist) save('co-lang', currentLang);
  }
  language(currentLang, false);
  all('.lang button').forEach(el => el.addEventListener('click', () => {
    language(el.lang);
    document.dispatchEvent(new CustomEvent('campus:language', { detail: currentLang }));
  }));
  document.addEventListener('campus:language', e => {
    if (e.detail === currentLang) return;
    language(e.detail);
  });

  /* ---------- Tablet menu overlay ---------- */
  const toggle = $('.menu'), top = $('.top'), menuNav = $('#menu'), mainEl = $('main'), footEl = $('footer');
  function setMenu(open) {
    body.classList.toggle('open', open);
    toggle.setAttribute('aria-expanded', String(open));
    mainEl.inert = footEl.inert = open;
    if (open) $('a', menuNav).focus({ preventScroll: true });
  }
  toggle.addEventListener('click', () => setMenu(!body.classList.contains('open')));
  top.addEventListener('click', e => { if (e.target.closest('a')) setMenu(false); });
  document.addEventListener('keydown', e => {
    if (phoneMode.matches) return;
    if (e.key === 'Escape' && body.classList.contains('open')) { setMenu(false); toggle.focus(); }
  });

  /* ---------- Header pill, progress bar, active nav link ---------- */
  const mark = $('#progress');
  const navLinks = all('#menu a[href^="#"]');
  let scheduled = false;
  function update() {
    scheduled = false;
    if (phoneMode.matches) return;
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
  }
  function request() { if (!scheduled) { scheduled = true; requestAnimationFrame(update); } }
  addEventListener('scroll', request, { passive: true });
  addEventListener('resize', () => {
    request();
    if (body.classList.contains('open') && toggle.offsetWidth === 0) setMenu(false);
  });

  /* ---------- Sample-data demos (local only; nothing leaves the page) ---------- */
  const ring = $('.trial .ring'), percent = $('#percent'), deltas = all('[data-delta]');
  function simulate(value) {
    const base = value === 'reset';
    const attended = base ? 17 : 17 + Number(value), total = base ? 20 : 21;
    const n = attended * 100 / total;
    percent.textContent = base ? '85%' : n.toFixed(1) + '%';
    ring.style.setProperty('--value', n.toFixed(1) + '%');
    deltas.forEach(b => b.setAttribute('aria-pressed', String(!base && b === deltas.find(d => d.dataset.delta === value))));
  }
  deltas.forEach(btn => btn.addEventListener('click', () => simulate(btn.dataset.delta)));

  for (const scope of all('.library, .agenda')) {
    const buttons = all('.options button', scope), panels = all('.files, .daily', scope);
    buttons.forEach((btn, i) => btn.addEventListener('click', () => {
      buttons.forEach((b, j) => b.setAttribute('aria-pressed', String(i === j)));
      panels.forEach((p, j) => { p.hidden = i !== j; });
    }));
  }

  /* ---------- Mode switches ---------- */
  phoneMode.addEventListener('change', () => {
    if (body.classList.contains('open')) setMenu(false);
    language(get('co-lang'), false);
    request();
  });
  document.fonts.ready.then(request);
  update();
})();
