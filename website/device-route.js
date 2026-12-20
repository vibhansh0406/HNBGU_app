(() => {
  const script = document.currentScript;
  const target = script?.dataset.mobileTarget;
  if (!target || location.pathname === target) return;
  if (new URLSearchParams(location.search).get('view') === 'desktop') return;
  if (matchMedia('(max-width: 720px), (max-height: 540px) and (pointer: coarse)').matches) {
    location.replace(target + location.search + location.hash);
  }
})();
