/* Optional, homepage-only GA4. No Google tag requests before affirmative consent. */
(() => {
  'use strict';
  const id = 'G-5N8X6FXK7H';
  const preference = 'campusone.ga4.consent.v1';
  const disableFlag = 'ga-disable-' + id;
  const section = document.getElementById('ga4-preferences');
  if (!section) return;
  const yes = section.querySelector('[data-ga4-allow]');
  const no = section.querySelector('[data-ga4-deny]');
  const status = section.querySelector('[data-ga4-status]');
  let choice = 'unset', loaded = false;
  window[disableFlag] = true;
  try { choice = localStorage.getItem(preference) || 'unset'; } catch (_) {}
  function render() {
    yes.disabled = choice === 'yes';
    no.disabled = choice === 'no';
    status.textContent = choice === 'yes' ? 'Google Analytics allowed.' :
      choice === 'no' ? 'Google Analytics disabled.' : 'Google Analytics disabled until you allow it.';
  }
  function start() {
    if (choice !== 'yes' || loaded) return;
    loaded = true;
    window[disableFlag] = false;
    window.dataLayer = window.dataLayer || [];
    function gtag() { window.dataLayer.push(arguments); }
    gtag('consent', 'default', {
      analytics_storage: 'granted', ad_storage: 'denied',
      ad_user_data: 'denied', ad_personalization: 'denied'
    });
    gtag('js', new Date());
    const page = location.origin + '/';
    gtag('config', id, {
      allow_google_signals: false, allow_ad_personalization_signals: false,
      send_page_view: false, cookie_prefix: 'co_ga4',
      page_location: page, page_referrer: '', page_title: 'CampusOne'
    });
    gtag('event', 'page_view', { send_to: id, page_location: page,
      page_referrer: '', page_title: 'CampusOne' });
    const tag = document.createElement('script');
    tag.async = true;
    tag.referrerPolicy = 'no-referrer';
    tag.src = 'https://www.googletagmanager.com/gtag/js?id=' + id;
    document.head.appendChild(tag);
  }
  function remember(value) {
    choice = value;
    try { localStorage.setItem(preference, value); } catch (_) {}
    render();
  }
  yes.addEventListener('click', () => { remember('yes'); start(); });
  no.addEventListener('click', () => {
    remember('no');
    window[disableFlag] = true;
    if (!loaded) return;
    for (const entry of document.cookie.split(';')) {
      const name = entry.trim().split('=')[0];
      if (!name.startsWith('co_ga4')) continue;
      const expired = name + '=; Max-Age=0; path=/; Secure; SameSite=Lax';
      document.cookie = expired;
      document.cookie = expired + '; domain=' + location.hostname;
    }
    location.reload();
  });
  window.addEventListener('storage', (e) => {
    if (e.key !== preference || e.newValue !== 'no') return;
    window[disableFlag] = true;
    location.reload();
  });
  render();
  start();
})();
