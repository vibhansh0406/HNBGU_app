(function () {
  'use strict';
  var monitored = { database: 0, cache: 1, api: 2 };
  function setState(svc, value) {
    var el = document.querySelector('[data-svc="' + svc + '"]');
    if (!el) return;
    el.className = 'state' + (value === 'reachable' ? ' ok' : '');
    el.innerHTML = '<span class="dot"></span>' + value;
  }
  fetch('/status/api/status')
    .then(function (r) { return r.json(); })
    .then(function (d) {
      Object.keys(monitored).forEach(function (k) {
        if (d && typeof d[k] === 'string') setState(k, d[k]);
      });
      var checked = document.getElementById('checkedAt');
      if (checked && d && d.checked_at) checked.textContent = 'Last checked: ' + d.checked_at;
    })
    .catch(function () {
      var checked = document.getElementById('checkedAt');
      if (checked) checked.textContent = 'Status check failed — please refresh.';
    });
})();
