/* CampusOne Fieldbook — progressively enhanced, local demos. No student data. */
(() => {
  'use strict';
  const q = (selector, root = document) => root.querySelector(selector);
  const qa = (selector, root = document) => Array.from(root.querySelectorAll(selector));
  const tabs = qa('[role="tab"]');
  const panels = tabs.map(tab => document.getElementById(tab.getAttribute('aria-controls')));
  const rail = q('.demo-tabs');
  const motion = window.matchMedia('(prefers-reduced-motion: reduce)');
  const mobile = window.matchMedia('(max-width: 600px)');
  const translated = qa('[data-hi]').map(el => [el, el.textContent]);
  const translatedLabels = qa('[data-hi-label]').map(el => [el, el.getAttribute('aria-label')]);
  let lang = 'en', active = 0, checkin = null;
  const today = new Date();
  let year = today.getFullYear(), month = today.getMonth(), chosen = today.getDate();
  const isHi = () => lang === 'hi';
  const locale = () => isHi() ? 'hi-IN' : 'en-IN';
  const text = (en, hi) => isHi() ? hi : en;
  const refreshMotion = () => requestAnimationFrame(() => window.ScrollTrigger?.refresh());
  const useMotion = () => window.gsap && !motion.matches;
  function setTab(index, options = {}) {
    if (index < 0 || index >= tabs.length) return;
    active = index;
    tabs.forEach((tab, i) => {
      tab.setAttribute('aria-selected', String(i === index));
      tab.tabIndex = i === index ? 0 : -1;
      panels[i].hidden = i !== index;
    });
    q('#demo-index').textContent = (index + 1) + ' / ' + tabs.length;
    q('#demo-prev').disabled = index === 0;
    q('#demo-next').disabled = index === tabs.length - 1;
    const button = tabs[index], width = rail.clientWidth;
    if (rail.scrollWidth > width) {
      const left = button.offsetLeft - rail.offsetLeft;
      if (left < rail.scrollLeft) rail.scrollLeft = left;
      else if (left + button.offsetWidth > rail.scrollLeft + width) rail.scrollLeft = left + button.offsetWidth - width;
    }
    if (options.focus) button.focus({preventScroll:true});
    if (options.animate && useMotion()) {
      const elements = qa('.demo-copy,.paper', panels[index]);
      gsap.killTweensOf(elements);
      gsap.fromTo(elements, {opacity:0.75, y:9}, {opacity:1,y:0,duration:.3,stagger:.04,ease:'power2.out',clearProps:'opacity,transform'});
    }
    refreshMotion();
  }
  tabs.forEach((tab, i) => {
    tab.addEventListener('click', () => setTab(i, {animate:true}));
    tab.addEventListener('keydown', event => {
      let next;
      if (event.key === 'ArrowRight' || event.key === 'ArrowDown') next = (i + 1) % tabs.length;
      else if (event.key === 'ArrowLeft' || event.key === 'ArrowUp') next = (i + tabs.length - 1) % tabs.length;
      else if (event.key === 'Home') next = 0;
      else if (event.key === 'End') next = tabs.length - 1;
      else return;
      event.preventDefault();
      setTab(next, {focus:true,animate:true});
    });
  });
  qa('[data-chapter]').forEach(link => link.addEventListener('click', () => setTab(Number(link.dataset.chapter), {animate:true})));
  q('#demo-prev').addEventListener('click', () => setTab(active - 1, {animate:true}));
  q('#demo-next').addEventListener('click', () => setTab(active + 1, {animate:true}));
  let gesture = null;
  const content = q('.demo-content');
  content.addEventListener('touchstart', event => {
    if (event.touches.length !== 1 || event.target.closest('button,a,summary,input,select')) {gesture = null; return;}
    gesture = {x:event.touches[0].clientX, y:event.touches[0].clientY};
  }, {passive:true});
  content.addEventListener('touchend', event => {
    if (!gesture || !event.changedTouches.length) return;
    const x = event.changedTouches[0].clientX - gesture.x, y = event.changedTouches[0].clientY - gesture.y;
    gesture = null;
    if (Math.abs(x)>60 && Math.abs(x)>Math.abs(y)*1.5) setTab(active+(x<0?1:-1),{animate:true});
  }, {passive:true});
  content.addEventListener('touchcancel', () => {gesture=null;},{passive:true});
  function renderAttendance(animate = false) {
    const attended = 17 + (checkin === 'present' ? 1 : 0), total = 20 + (checkin ? 1 : 0);
    const value = attended / total * 100;
    q('#attendance-count').textContent = attended + ' / ' + total;
    q('#attendance-percent').textContent = new Intl.NumberFormat(locale(), {maximumFractionDigits:1}).format(value)+'%';
    q('#attendance-status').textContent = value>=75 ? text('Above target','लक्ष्य से ऊपर') : text('Below target','लक्ष्य से नीचे');
    const ring = q('#attendance-ring');
    ring.style.setProperty('--value', value+'%');
    qa('[data-checkin]').forEach(button => button.setAttribute('aria-pressed',String(button.dataset.checkin===checkin)));
    if (animate && useMotion()) gsap.fromTo(ring,{scale:.96},{scale:1,duration:.25,ease:'power2.out',clearProps:'transform'});
  }
  qa('[data-checkin]').forEach(button => button.addEventListener('click', () => {checkin = button.dataset.checkin;renderAttendance(true);}));
  q('#reset-att').addEventListener('click', () => {checkin = null;renderAttendance(true);});
  function renderCalendar(focus = false) {
    const grid = q('#calendar-days');
    grid.replaceChildren();
    const fmt = new Intl.DateTimeFormat(locale(),{month:'long',year:'numeric'});
    q('#calendar-month').textContent = fmt.format(new Date(year,month,1));
    const weekday = new Intl.DateTimeFormat(locale(),{weekday:'short'});
    for (let i=0;i<7;i++) {
      const el=document.createElement('span'); el.className='day-name';
      el.textContent=weekday.format(new Date(2024,0,1+i));grid.append(el);
    }
    const offset=(new Date(year,month,1).getDay()+6)%7;
    for(let i=0;i<offset;i++) {const gap=document.createElement('span');gap.setAttribute('aria-hidden','true');grid.append(gap);}
    const days=new Date(year,month+1,0).getDate();
    const full=new Intl.DateTimeFormat(locale(),{dateStyle:'full'});
    for(let day=1;day<=days;day++) {
      const button=document.createElement('button');
      button.type='button';button.textContent=String(day);
      button.setAttribute('aria-pressed',String(chosen===day));
      button.setAttribute('aria-label',full.format(new Date(year,month,day))+(day===12 ? text(', sample academic event',', उदाहरण शैक्षणिक कार्यक्रम'):''));
      if(year===today.getFullYear()&&month===today.getMonth()&&day===today.getDate()) {button.classList.add('today');button.setAttribute('aria-current','date');}
      if(day===12) button.classList.add('event');
      button.addEventListener('click',()=>{chosen=day;renderCalendar(true);});
      grid.append(button);
      if(focus&&chosen===day) button.focus({preventScroll:true});
    }
    q('#calendar-event').textContent=chosen===12 ? text('12 · Sample academic planning event (not an actual university date).','12 · उदाहरण शैक्षणिक कार्यक्रम (वास्तविक यूनिवर्सिटी तिथि नहीं)।') : text('No sample event on this date.','इस तारीख पर कोई उदाहरण कार्यक्रम नहीं।');
  }
  function moveMonth(delta) {
    const next=new Date(year,month+delta,1); year=next.getFullYear();month=next.getMonth();chosen=1;renderCalendar();refreshMotion();
  }
  q('#prev-month').addEventListener('click',()=>moveMonth(-1));
  q('#next-month').addEventListener('click',()=>moveMonth(1));
  function localize(value) {
    lang=value==='hi'?'hi':'en';
    document.documentElement.lang=lang;
    translated.forEach(([el,en])=>{el.textContent=isHi()?el.dataset.hi:en;});
    translatedLabels.forEach(([el,en])=>el.setAttribute('aria-label',isHi()?el.dataset.hiLabel:en));
    q('#language').textContent=text('हिन्दी','English');
    q('#language').setAttribute('aria-label',text('Switch to Hindi','Switch to English'));
    renderAttendance();renderCalendar();
    try {localStorage.setItem('campusone-site-language',lang);}catch {}
    refreshMotion();
  }
  q('#language').addEventListener('click',()=>localize(isHi()?'en':'hi'));
  const sticky=q('#mobile-download');
  const updateSticky=()=>{
    const hero=q('.hero-actions').getBoundingClientRect(), download=q('#download').getBoundingClientRect();
    sticky.hidden=!mobile.matches || hero.bottom>0 || (download.top<window.innerHeight && download.bottom>0);
  };
  let pending=false;
  function scheduleSticky() {if(!pending){pending=true;requestAnimationFrame(()=>{pending=false;updateSticky();});}}
  window.addEventListener('scroll',scheduleSticky,{passive:true});
  window.addEventListener('resize',scheduleSticky,{passive:true});
  const legacy={'#features':'#experience','#intelligence':'#faq'};
  function handleHash() {
    if (location.hash==='#privacy') q('#privacy').open=true;
    const target=legacy[location.hash];
    if(target) q(target)?.scrollIntoView({behavior:motion.matches?'instant':'smooth'});
  }
  window.addEventListener('hashchange',handleHash);
  document.documentElement.classList.add('js');
  let saved='en';try{saved=localStorage.getItem('campusone-site-language')||'en';}catch {}
  localize(saved);setTab(0);updateSticky();handleHash();
  if(window.gsap && window.ScrollTrigger) {
    gsap.registerPlugin(ScrollTrigger);
    const mm=gsap.matchMedia();
    mm.add({desktop:'(min-width: 961px)',mobile:'(max-width: 960px)',reduce:'(prefers-reduced-motion: reduce)'}, context=>{
      if(context.conditions.reduce)return;
      gsap.fromTo('.hero-copy',{opacity:.78,y:14},{opacity:1,y:0,duration:.55,ease:'power2.out',clearProps:'opacity,transform'});
      gsap.fromTo('.scene-photo',{scale:1.025},{scale:1.085,duration:.65,ease:'power2.out'});
      if(context.conditions.desktop) {
        gsap.to('.scene-photo',{scale:1.16,scrollTrigger:{trigger:'.hero-visual',start:'top 25%',end:'bottom top',scrub:.4}});
        const stories=qa('.story');
        stories.slice(0,-1).forEach((story,i)=>gsap.to(story,{scale:.96,opacity:.91,scrollTrigger:{trigger:stories[i+1],start:'top 72%',end:'top 155px',scrub:.45}}));
      }
    });
    document.fonts?.ready.then(refreshMotion);
  }
})();
