(() => {
  const $=s=>document.querySelector(s), $$=s=>[...document.querySelectorAll(s)];
  const screens=$$('[data-screen]'), tabs=$$('[data-tab]');
  const aliases={experience:'try', campus:'more', faq:'more', privacy:'more'};
  const translated=$$('[data-hi]').map(el=>[el,el.textContent]);
  let lang='en', selectedCheckin=null, selectedDate=null;
  let month=new Date();month=new Date(month.getFullYear(),month.getMonth(),1);
  try{lang=localStorage.getItem('campusone-site-language')||localStorage.getItem('co-lang')||'en'}catch{}
  lang=lang==='hi'?'hi':'en';
  function route(focus=false){
    const hash=location.hash.slice(1)||'home';const requested=aliases[hash]||hash;
    const current=screens.some(s=>s.id===requested)?requested:'home';
    screens.forEach(s=>{s.hidden=s.id!==current});
    tabs.forEach(t=>{if(t.dataset.tab===(current.startsWith('try-')?'try':current))t.setAttribute('aria-current','page');else t.removeAttribute('aria-current')});
    if(aliases[hash]==='more'){const detail=document.getElementById(hash);if(detail?.tagName==='DETAILS') detail.open=true;}
    if(focus&&hash!=='main'){window.scrollTo(0,0);document.getElementById(current)?.querySelector('h1')?.focus({preventScroll:true});}
  }
  function attendance(){const present=17+(selectedCheckin==='present'?1:0),total=20+(selectedCheckin?1:0),pct=Math.round(present/total*100);$('#att-count').textContent=present+' / '+total;$('#att-percent').textContent=pct+'%';$('#ring').style.setProperty('--progress',pct+'%');$$('[data-checkin]').forEach(b=>b.setAttribute('aria-pressed',String(b.dataset.checkin===selectedCheckin)))}
  function calendar(){
    const locale=lang==='hi'?'hi-IN':'en-IN', year=month.getFullYear(), m=month.getMonth(),grid=$('#calendar'),today=new Date();grid.replaceChildren();
    $('#month').textContent=month.toLocaleDateString(locale,{month:'long',year:'numeric'});
    for(let i=0;i<7;i++){const span=document.createElement('span');span.className='weekday';span.textContent=new Date(2025,0,5+i).toLocaleDateString(locale,{weekday:'short'});grid.append(span)}
    for(let i=0;i<month.getDay();i++){const el=document.createElement('span');el.setAttribute('aria-hidden','true');grid.append(el)}
    for(let i=1;i<=new Date(year,m+1,0).getDate();i++){const date=new Date(year,m,i),b=document.createElement('button');b.type='button';b.textContent=i;b.setAttribute('aria-label',date.toLocaleDateString(locale,{dateStyle:'full'}));b.setAttribute('aria-pressed',String(selectedDate?.getTime()===date.getTime()));if(date.toDateString()===today.toDateString()){b.className='today';b.setAttribute('aria-current','date')}b.onclick=()=>{selectedDate=date;calendar();grid.querySelector('[aria-pressed="true"]')?.focus()};grid.append(b)}
    $('#date-note').textContent=selectedDate&&selectedDate.getMonth()===m&&selectedDate.getFullYear()===year?selectedDate.toLocaleDateString(locale,{dateStyle:'full'})+' · '+(lang==='hi'?'लाइव कार्यक्रम उपलब्ध नहीं':'No live events in this demo'):(lang==='hi'?'तारीख चुनें':'Select a date');
    $('#prev-month').setAttribute('aria-label',lang==='hi'?'पिछला महीना':'Previous month');$('#next-month').setAttribute('aria-label',lang==='hi'?'अगला महीना':'Next month');
  }
  function translate(){document.documentElement.lang=lang;translated.forEach(([el,en])=>{el.textContent=lang==='hi'?el.dataset.hi:en});$('#language').textContent=lang==='hi'?'English':'हिन्दी';$('#language').setAttribute('aria-label',lang==='hi'?'Switch to English':'Switch to Hindi');calendar()}
  $('#language').addEventListener('click',()=>{lang=lang==='hi'?'en':'hi';try{localStorage.setItem('campusone-site-language',lang);localStorage.setItem('co-lang',lang)}catch{}translate()});
  $$('[data-checkin]').forEach(b=>b.addEventListener('click',()=>{selectedCheckin=b.dataset.checkin;attendance()}));$('#att-reset').addEventListener('click',()=>{selectedCheckin=null;attendance()});
  $('#prev-month').onclick=()=>{month=new Date(month.getFullYear(),month.getMonth()-1,1);calendar()};$('#next-month').onclick=()=>{month=new Date(month.getFullYear(),month.getMonth()+1,1);calendar()};
  document.documentElement.classList.add('enhanced');window.addEventListener('hashchange',()=>route(true));translate();attendance();route();
})();
