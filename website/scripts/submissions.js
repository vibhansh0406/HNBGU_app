(() => {
  'use strict';
  const tableBody = document.querySelector('#submissions-table tbody');
  const empty = document.getElementById('submissions-empty');
  const table = document.getElementById('submissions-table');
  const tr = (en, hi) => (document.documentElement.lang === 'hi' ? hi : en);

  function fmtDate(iso) {
    if (!iso) return '-';
    try {
      return new Intl.DateTimeFormat(document.documentElement.lang === 'hi' ? 'hi-IN' : 'en-IN', {
        day: 'numeric', month: 'short', year: 'numeric', hour: 'numeric', minute: '2-digit',
      }).format(new Date(iso));
    } catch { return iso; }
  }

  function shortIp(ip) {
    if (!ip) return '-';
    const parts = ip.split('.');
    if (parts.length === 4) return parts.slice(0, 3).join('.') + '.•';
    return ip.slice(0, 8) + '•••';
  }

  function shortDevice(ua) {
    if (!ua) return '-';
    const m = ua.match(/\(([^)]*)\)/);
    return m ? m[1].slice(0, 40) : ua.slice(0, 40);
  }

  function render(list) {
    if (!list || list.length === 0) {
      empty.hidden = false; table.hidden = true;
      return;
    }
    empty.hidden = true; table.hidden = false;
    tableBody.innerHTML = '';
    for (const r of list) {
      const trEl = document.createElement('tr');
      trEl.innerHTML = `
        <td>${r.type === 'early_access' ? tr('Early access', 'अर्ली एक्सेस') : tr('App review', 'ऐप रिव्यू')}</td>
        <td>${r.name}</td>
        <td>${r.email || r.contact || '-'}</td>
        <td>${shortIp(r.ip)}</td>
        <td>${r.type === 'app_review' ? (r.device || '-') : shortDevice(r.device)}</td>
        <td>${r.course || '-'}<br>${r.year || '-'}</td>
        <td>${r.rating ? tr(r.rating + '/5', r.rating + '/5') : r.interest || '-'}</td>
        <td style="max-width:220px">${r.feedback || '-'}</td>
        <td>${fmtDate(r.created_at)}</td>
      `;
      tableBody.appendChild(trEl);
    }
  }

  fetch('/api/submissions')
    .then((resp) => resp.json())
    .then((data) => render(data && data.submissions))
    .catch(() => { empty.hidden = false; table.hidden = true; empty.textContent = tr('List load failed. Refresh to retry.', 'सूची लोड नहीं हो सकी। पेज रीफ़्रेश करें।'); });
})();
