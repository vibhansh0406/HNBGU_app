(function () {
  'use strict';
  var root = document.documentElement;
  var titleEn = document.title;
  var titleHi = root.dataset.titleHi || titleEn;
  var phrases = [].slice.call(document.querySelectorAll('[data-hi]'));
  phrases.forEach(function (el) { el.dataset.en = el.textContent; });
  var lang = 'en';
  var monitored = { database: 0, cache: 1, api: 2 };
  var stateText = {
    reachable: ['reachable', 'पहुँच में'],
    unreachable: ['unreachable', 'पहुँच से बाहर'],
    'not monitored': ['not monitored', 'मॉनिटर नहीं'],
    checking: ['checking…', 'जाँच हो रही है…'],
    failed: ['check failed', 'जाँच विफल']
  };
  var reply = null;
  var failed = false;

  function has(key) { return Object.prototype.hasOwnProperty.call(stateText, key); }
  function pick(pair) { return lang === 'hi' ? pair[1] : pair[0]; }
  function get(key) { try { return localStorage.getItem(key); } catch (e) { return null; } }
  function save(key, value) { try { localStorage.setItem(key, value); } catch (e) {} }

  function setState(svc, value, cls) {
    var el = document.querySelector('[data-svc="' + svc + '"]');
    if (!el) return;
    el.className = 'state' + (cls ? ' ' + cls : '');
    el.textContent = '';
    var dot = document.createElement('span');
    dot.className = 'dot';
    el.appendChild(dot);
    el.appendChild(document.createTextNode(has(value) ? pick(stateText[value]) : value));
  }

  function renderStates() {
    Object.keys(monitored).forEach(function (svc) {
      var value = reply && typeof reply[svc] === 'string' ? reply[svc] : '';
      if (value) {
        var cls = value === 'reachable' ? 'ok' : value === 'not monitored' ? '' : 'bad';
        setState(svc, value, cls);
      } else {
        setState(svc, failed ? 'failed' : 'checking', failed ? 'bad' : '');
      }
    });
  }

  function formatChecked(iso) {
    var d = new Date(iso);
    if (isNaN(d.getTime())) return iso;
    try {
      return new Intl.DateTimeFormat(lang === 'hi' ? 'hi-IN' : 'en-IN', {
        day: 'numeric', month: 'short', hour: 'numeric', minute: '2-digit'
      }).format(d);
    } catch (e) {
      return d.toLocaleString();
    }
  }

  function renderChecked() {
    var el = document.getElementById('checkedAt');
    if (!el) return;
    if (reply && typeof reply.checked_at === 'string') {
      el.textContent = (lang === 'hi' ? 'आख़िरी जाँच: ' : 'Last checked: ') + formatChecked(reply.checked_at);
    } else if (failed || reply) {
      el.textContent = lang === 'hi' ? 'स्थिति जाँच विफल रही — पेज रीफ़्रेश करो।' : 'Status check failed — please refresh.';
    } else {
      el.textContent = lang === 'hi' ? 'नवीनतम जाँच लोड हो रही है…' : 'Loading latest check…';
    }
  }

  function translate(next, persist) {
    lang = next === 'hi' ? 'hi' : 'en';
    root.lang = lang;
    document.title = lang === 'hi' ? titleHi : titleEn;
    phrases.forEach(function (el) { el.textContent = lang === 'hi' ? el.dataset.hi : el.dataset.en; });
    [].forEach.call(document.querySelectorAll('.lang button'), function (el) {
      el.setAttribute('aria-pressed', String(el.lang === lang));
    });
    renderStates();
    renderChecked();
    if (persist) save('co-lang', lang);
  }

  [].forEach.call(document.querySelectorAll('.lang button'), function (el) {
    el.addEventListener('click', function () { translate(el.lang, true); });
  });

  translate(get('co-lang'), false);
  fetch('/status/api/status')
    .then(function (r) { return r.json(); })
    .then(function (d) {
      reply = d && typeof d === 'object' && !Array.isArray(d) ? d : {};
      if (typeof reply.checked_at !== 'string') failed = true;
      renderStates();
      renderChecked();
    })
    .catch(function () {
      failed = true;
      renderStates();
      renderChecked();
    });
})();
