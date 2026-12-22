(() => {
  'use strict';
  const site = document.querySelector('#m-site');
  if (!site) return;
  const phone = matchMedia('(max-width:700px), (max-width:960px) and (max-height:540px) and (orientation:landscape)');
  const root = document.documentElement;
  const q = (selector, scope = site) => scope.querySelector(selector);
  const all = (selector, scope = site) => [...scope.querySelectorAll(selector)];
  const views = all('[data-m-view]');
  const nav = all('[data-m-nav]');
  const featureButtons = all('[data-m-feature]');
  const featurePanels = all('[data-m-panel]');
  const validViews = new Set(views.map(el => el.dataset.mView));
  const validFeatures = new Set(featurePanels.map(el => el.dataset.mPanel));
  const desktopAnchors = {home:'home',experience:'explore',features:'explore',community:'join',download:'install',faq:'install',main:'home'};
  const mobileAnchors = {home:'home',explore:'experience',join:'community',install:'download'};
  const words = all('[data-m-hi]');
  words.forEach(el => { el.dataset.mEn = el.textContent; });
  let currentView = '';
  let currentFeature = 'attendance';
  let currentLang = 'en';
  let lastAttendance = 'reset';
  let focusAfterRoute = false;
  const getLang = () => { try { return localStorage.getItem('co-lang') === 'hi' ? 'hi' : 'en'; } catch { return 'en'; } };
  const saveLang = value => { try { localStorage.setItem('co-lang', value); } catch {} };
  const feedback = q('[data-m-att-feedback]');
  function attendanceState(value) {
    lastAttendance = value;
    const base = value === 'reset';
    const total = base ? 20 : 21;
    const attended = base ? 17 : 17 + Number(value);
    const percent = +(attended * 100 / total).toFixed(1);
    q('[data-m-percent]').textContent = percent + '%';
    q('[data-m-classes]').textContent = attended + ' / ' + total;
    q('.m-ring').style.setProperty('--m-value', percent + '%');
    q('.m-ring').setAttribute('aria-label', (currentLang==='hi'?'उदाहरण अटेंडेंस ':'Sample attendance ')+percent+'%');
    all('[data-m-delta]').forEach(el => el.setAttribute('aria-pressed', String(!base && el.dataset.mDelta === value)));
    const copy = base
      ? ['Choose an option to simulate.', 'सिमुलेशन के लिए विकल्प चुनें।']
      : value === '1'
        ? ['One more class attended. Your attendance improves.', 'एक और क्लास अटेंड की। आपकी अटेंडेंस बढ़ी।']
        : ['One class missed. Your attendance decreases.', 'एक क्लास मिस की। आपकी अटेंडेंस घटी।'];
    feedback.textContent = base ? copy[currentLang === 'hi' ? 1 : 0] : percent+'% · '+copy[currentLang === 'hi' ? 1 : 0];
  }
  function language(lang, persist = false) {
    currentLang = lang === 'hi' ? 'hi' : 'en';
    if (phone.matches) {
      root.lang = currentLang;
      document.title = currentLang === 'hi' ? 'CampusOne — HNBGU के छात्रों के लिए' : 'CampusOne — Your campus. One place.';
    }
    words.forEach(el => { el.textContent = currentLang === 'hi' ? el.dataset.mHi : el.dataset.mEn; });
    all('.m-language button').forEach(el => el.setAttribute('aria-pressed', String(el.lang === currentLang)));
    attendanceState(lastAttendance);
    if (persist) {
      saveLang(currentLang);
      document.dispatchEvent(new CustomEvent('campus:language', {detail:currentLang}));
    }
  }
  function animate(el) {
    el.classList.remove('m-enter');
    if (!matchMedia('(prefers-reduced-motion:reduce)').matches) {
      requestAnimationFrame(() => el.classList.add('m-enter'));
    }
  }
  function showFeature(key, motion = false) {
    if (!validFeatures.has(key)) key = 'attendance';
    const changed = key !== currentFeature;
    currentFeature = key;
    featureButtons.forEach(el => el.setAttribute('aria-pressed', String(el.dataset.mFeature === key)));
    featurePanels.forEach(el => {
      const selected = el.dataset.mPanel === key;
      el.hidden = false; // stacked page: every feature section stays visible
      if (selected && motion && changed) animate(el);
    });
  }
  function parseRoute() {
    const hash = location.hash.slice(1);
    if (hash.startsWith('m-')) {
      const [view, feature] = hash.slice(2).split('/');
      if (validViews.has(view)) return {view, feature:validFeatures.has(feature) ? feature : currentFeature};
    }
    if (hash.startsWith('demo-')) {
      const order = ['attendance','timetable','notices','notes','campus'];
      return {view:'explore',feature:order[Number(hash.slice(5))] || 'attendance'};
    }
    return {view:desktopAnchors[hash] || 'home',feature:currentFeature};
  }
  function route({scroll = true} = {}) {
    if (!phone.matches) return;
    const {view, feature} = parseRoute();
    showFeature(feature, false);
    views.forEach(el => { el.hidden = false; }); // one stacked page: views are sections, not screens
    nav.forEach(el => {
      if (el.dataset.mNav === view) el.setAttribute('aria-current','page');
      else el.removeAttribute('aria-current');
    });
    currentView = view;
    focusAfterRoute = false;
  }
  function navigate(view, feature) {
    const hash = '#m-' + view + (feature ? '/' + feature : '');
    if (location.hash !== hash) history.pushState(null,'',hash);
    if (feature) showFeature(feature, true);
    const target = feature
      ? q('[data-m-panel="' + feature + '"]')
      : q('[data-m-view="' + view + '"]');
    if (target) target.scrollIntoView({behavior: matchMedia('(prefers-reduced-motion:reduce)').matches ? 'auto' : 'smooth', block:'start'});
  }
  function switchMode() {
    if (phone.matches) {
      document.body.classList.remove('open');
      root.classList.add('m-enhanced');
      language(getLang());
      currentView = '';
      route();
    } else {
      root.classList.remove('m-enhanced');
      if (location.hash.startsWith('#m-')) {
        const {view} = parseRoute();
        history.replaceState(null,'','#'+mobileAnchors[view]);
        requestAnimationFrame(() => document.getElementById(mobileAnchors[view])?.scrollIntoView({behavior:'instant'}));
      }
    }
  }
  site.addEventListener('click', e => {
    if (!phone.matches) return;
    const link = e.target.closest('a[href^="#m-"]');
    if (link && !e.ctrlKey && !e.metaKey && !e.shiftKey && !e.altKey) {
      const [view, feature] = link.getAttribute('href').slice(3).split('/');
      if (!validViews.has(view)) return;
      e.preventDefault();
      focusAfterRoute = e.detail === 0;
      navigate(view, feature);
      return;
    }
    const featureButton = e.target.closest('[data-m-feature]');
    if (featureButton) {
      navigate('explore', featureButton.dataset.mFeature);
      return;
    }
    const languageButton = e.target.closest('.m-language button');
    if (languageButton) {
      language(languageButton.lang,true);
      return;
    }
    const sim = e.target.closest('[data-m-delta]');
    if (sim) {
      attendanceState(sim.dataset.mDelta);
      return;
    }
    const day = e.target.closest('[data-m-day]');
    if (day) {
      const value = day.dataset.mDay;
      all('[data-m-day]').forEach(el => el.setAttribute('aria-pressed',String(el===day)));
      all('[data-m-schedule]').forEach(el => {el.hidden = el.dataset.mSchedule !== value;});
      return;
    }
    const study = e.target.closest('[data-m-study]');
    if (study) {
      const value = study.dataset.mStudy;
      all('[data-m-study]').forEach(el => el.setAttribute('aria-pressed',String(el===study)));
      all('[data-m-study-panel]').forEach(el => {el.hidden = el.dataset.mStudyPanel !== value;});
    }
  });
  addEventListener('popstate',() => route());
  addEventListener('hashchange',() => route());
  document.addEventListener('campus:language', e => {if(!phone.matches)language(e.detail);});
  const offline = () => {q('.m-offline').hidden = navigator.onLine;};
  addEventListener('online',offline);
  addEventListener('offline',offline);
  phone.addEventListener('change',switchMode);
  switchMode();
  offline();
})();
