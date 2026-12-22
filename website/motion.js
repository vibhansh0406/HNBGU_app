(() => {
  'use strict';
  const phoneMode=matchMedia('(max-width:700px), (max-width:960px) and (max-height:540px) and (orientation:landscape)');
  let initialized=false;
  function startDesktop(){
  if(initialized||phoneMode.matches)return;
  initialized=true;
  const $ = (q,scope=document) => scope.querySelector(q);
  const all = (q,scope=document) => Array.from(scope.querySelectorAll(q));
  const root=document.documentElement, body=document.body;
  const home=$('#home'), hero=$('.stage'), rig=$('.rig'), story=$('#experience'), deck=$('.showcase');
  const chapters=all('.chapters a'), slides=all('.slides article'), screens=all('.screen');
  const clamp=(x)=>Math.max(0,Math.min(1,x));
  const handheld=matchMedia('(max-width:1150px)');
  const mobile=matchMedia('(max-width:760px)'), reduced=matchMedia('(prefers-reduced-motion:reduce)');
  const get=(key)=>{try{return localStorage.getItem(key)}catch{return null}};
  const save=(key,value)=>{try{localStorage.setItem(key,value)}catch{}};
  let motion=!reduced.matches && get('co-motion')!=='off';
  let active=-1, geometry={}, scheduled=false;
  root.classList.add('js');
  function setMotion(enabled){
    motion=enabled&&!reduced.matches;
    root.classList.toggle('motion',motion);
    $('#pause').setAttribute('aria-pressed',String(!motion));
    $('#pause').hidden=reduced.matches;
    
  }
  setMotion(motion);
  if(!get('co-visited') && !location.hash && motion){
    root.classList.add('first');
    save('co-visited','yes');
    setTimeout(()=>root.classList.remove('first'),1550);
  }
  $('#pause').onclick=()=>{
    setMotion(!motion);
    save('co-motion',motion?'on':'off');
    measure();
  };
  reduced.onchange=()=>{setMotion(!reduced.matches && get('co-motion')!=='off');measure()};
  const words=all('[data-hi]');
  words.forEach(el=>el.dataset.en=el.textContent);
  function language(lang){
    root.lang=lang;
    words.forEach(el=>el.textContent=el.dataset[lang]);
    all('.lang button').forEach(el=>el.setAttribute('aria-pressed',String(el.lang===lang)));
    document.title=lang==='hi'?'CampusOne — HNBGU के लिए नोटिस, अटेंडेंस और टाइमटेबल':'CampusOne — Notices, attendance and timetable for HNBGU students';
    save('co-lang',lang);
  }
  language(get('co-lang')==='hi'?'hi':'en');
  all('.lang button').forEach(el=>el.onclick=()=>{language(el.lang);measure();document.fonts.ready.then(measure)});
  const toggle=$('.menu');
  function menu(open){
    body.classList.toggle('open',open);
    toggle.setAttribute('aria-expanded',String(open));
    $('main').inert=$('footer').inert=open;
    if(open)$('#menu a').focus({preventScroll:true});
  }
  toggle.onclick=()=>menu(!body.classList.contains('open'));
  $('.top').addEventListener('click',e=>{if(e.target.closest('a'))menu(false)});
  document.addEventListener('keydown',e=>{
    if(phoneMode.matches)return;
    if(e.key==='Escape'&&body.classList.contains('open')){menu(false);toggle.focus()}
  });
  // The destination of each floating card is a slot inside the untransformed dashboard.
  const orbits=all('.orbit');
  function centerOfSlot(el){
    let x=el.offsetWidth/2,y=el.offsetHeight/2;
    for(let p=el;p && p!==rig;p=p.offsetParent){x+=p.offsetLeft;y+=p.offsetTop}
    return {x,y};
  }
  const nav=all('#menu a[href^="#"]'), land=$('.garwhal'), finale=$('#download');
  function measure(){
    if(phoneMode.matches)return;
    const pause=$('#pause'), pauseHost=handheld.matches?$('.controls'):$('.bottom');
    if(pause.parentElement!==pauseHost)pauseHost.append(pause);
    home.classList.remove('past','compact');
    if(toggle.offsetWidth===0 && body.classList.contains('open'))menu(false);
    const pin=motion && getComputedStyle(hero).position==='sticky' && hero.offsetHeight<=innerHeight+4;
    home.classList.toggle('compact',!pin);
    deck.style.setProperty('--control-y', (demo.offsetTop+demo.offsetHeight/2)+'px');
    const locked=getComputedStyle(deck).position==='sticky';
    geometry={
      pin,rigX:rig.offsetLeft,heroH:hero.offsetHeight,
      demoX:demo.offsetLeft+demo.offsetWidth/2,demoY:demo.offsetTop+demo.offsetHeight/2,
      ratio:rig.offsetWidth ? demo.offsetWidth/(1.12*rig.offsetWidth) : 1,deckH:deck.offsetHeight,landH:land.offsetHeight,
      range:Math.max(1,home.offsetHeight-hero.offsetHeight),
      start:story.offsetTop,run:locked?story.offsetHeight-deck.offsetHeight:0,
      width:$('.intro').offsetWidth,
      dy:hero.offsetHeight*.52-rig.offsetTop,
      links:nav.map(a=>$(a.hash).offsetTop),
      land:land.offsetTop,final:finale.offsetTop,finalEnd:finale.offsetTop+finale.offsetHeight,
      length:Math.max(1,root.scrollHeight-innerHeight)
    };
    if(rig.offsetWidth)orbits.forEach(el=>{
      const dest=centerOfSlot($(el.dataset.dest,rig)),src=centerOfSlot(el);
      el.style.setProperty('--mx',(dest.x-src.x)+'px');
      el.style.setProperty('--my',(dest.y-src.y)+'px');
    });
    update();
  }
  function count(el,to,places=0,suffix='',ring=null){
    const start=performance.now();
    function frame(now){
      if(!el.isConnected)return;
      const u=motion?clamp((now-start)/850):1;
      const n=to*(1-(1-u)**3);
      el.textContent=n.toFixed(places)+suffix;
      if(ring)ring.style.setProperty('--value',n+'%');
      if(u<1)requestAnimationFrame(frame);
    }
    requestAnimationFrame(frame);
  }
  function activate(i){
    if(active===i)return;
    active=i;
    chapters.forEach((el,j)=>{
      el.setAttribute('aria-current',String(j===i));
      screens[j].classList.toggle('on',j===i);
      slides[j].classList.toggle('on',j===i);
    });
    $('.controls output').textContent='0'+(i+1)+' / 05';
    const rail=chapters[i].parentElement;
    if(rail.scrollWidth>rail.clientWidth){
      const r=rail.getBoundingClientRect(), a=chapters[i].getBoundingClientRect();
      if(a.left<r.left||a.right>r.right)rail.scrollTo({left:rail.scrollLeft+a.left-r.left,behavior:motion?'smooth':'instant'});
    }
    if(i===0)count($('.s0 strong'),85,0,'%',$('.s0 .ring'));
  }
  const demo=$('.demo');
  const interactive=all('.options,.community .buttons,summary,.controls,.chapters,.foot,footer nav');
  const heroLinks=all('.copy a');
  const mark=$('#progress'),copy=$('.copy'),scrollLink=$('.scroll'),last=$('.lastphone'),hill=$('.land');
  function update(){
    scheduled=false;
    if(phoneMode.matches)return;
    const y=scrollY,g=geometry;
    body.classList.toggle('scrolled',y>30);
    const showCTA=!body.classList.contains('open') && mobile.matches && y>=g.start-35 && (y+innerHeight<g.final+120||y>g.finalEnd-80);
    const obscures=showCTA&&interactive.some(el=>{
      const rect=el.getBoundingClientRect();
      return rect.top<innerHeight+4 && rect.bottom>innerHeight-88;
    });
    body.classList.toggle('mobilecta',showCTA&&!obscures);
    mark.style.transform='scaleX('+clamp(y/g.length)+')';
    let current=-1,pos=-Infinity;
    g.links.forEach((v,i)=>{if(y+innerHeight*.34>=v&&v>pos){current=i;pos=v}});
    nav.forEach((el,i)=>el.classList.toggle('active',i===current&&y<g.finalEnd));
    if(y<=g.start || !home.classList.contains('past')){
    home.classList.toggle('past',y>g.start);
    const u=g.pin?clamp(y/g.range):0;
    const p=u*u*(3-2*u);
    home.style.setProperty('--p',p);
    home.style.setProperty('--fade',clamp(u*2.65));
    home.style.setProperty('--fade-out',clamp((p-.49)*2.5));
    home.style.setProperty('--reveal',clamp((u-.54)*2.6));
    // Match the centre and size of the next phone before crossfading the UI.
    const travel=g.pin?clamp((y-g.range)/(g.start-g.range)):0;
    const blend=travel*travel*(3-2*travel);
    const dx=p*(g.width*.5-g.rigX);
    const tx=g.demoX-g.width/2;
    const ty=g.demoY-g.heroH*.52;
    const handoff=mobile.matches?clamp((travel-.10)/.26):clamp((travel-.78)/.21);
    const ratio=g.ratio;
    home.style.setProperty('--dx',dx+blend*tx+'px');
    home.style.setProperty('--dy',p*g.dy+blend*ty+travel*(g.start-g.range)+'px');
    home.style.setProperty('--size',1+blend*(ratio-1));
    home.style.setProperty('--visible',1-handoff);
    home.style.setProperty('--tail',1-clamp(travel*2.8));
    demo.style.opacity=g.pin?handoff:1;
    copy.classList.toggle('out',u>.38);
    heroLinks.forEach(el=>el.tabIndex=u>.38?-1:0);
    rig.style.pointerEvents=p>.89?'none':'auto';
    scrollLink.inert=u>.38;
    orbits.forEach(el=>el.inert=p>.89 || !el.getClientRects().length);
    }
    if(g.run>0)activate(Math.min(4,Math.floor(clamp((y-g.start)/g.run)*5)));
    if(motion){
      
      last.style.setProperty('--lift',48*(1-clamp((y+innerHeight-g.final)/(innerHeight*.66)))+'%');
    }else{hill.style.removeProperty('--hill');last.style.removeProperty('--lift')}
  }
  function request(){if(!scheduled){scheduled=true;requestAnimationFrame(update)}}
  addEventListener('scroll',request,{passive:true});
  addEventListener('resize',measure);
  if('ResizeObserver' in window){
  const observer=new ResizeObserver(measure);
  [home,deck,body].forEach(e=>observer.observe(e));
  }
  activate(0);measure();document.fonts.ready.then(measure);
  function go(i,fromHero=false){
    i=(i+5)%5;
    if(geometry.run>0){
      scrollTo({top:geometry.start+(i+.44)*geometry.run/5,behavior:fromHero?'smooth':'instant'});
    }else{
      activate(i);
      if(fromHero)story.scrollIntoView();
    }
  }
  all('a[href^="#demo-"]').forEach(a=>a.onclick=e=>{
    if(e.ctrlKey||e.metaKey)return;
    e.preventDefault();go(Number(a.hash.slice(6)),a.classList.contains('widget'));
  });
  $('.prev').onclick=()=>go(active-1);
  $('.next').onclick=()=>go(active+1);
  if(/^#demo-[0-4]$/.test(location.hash))go(+location.hash.slice(-1),true);
  let start;
  demo.addEventListener('touchcancel',()=>{start=null},{passive:true});
  demo.addEventListener('touchstart',e=>{start=e.touches.length===1?e.touches[0]:null},{passive:true});
  demo.addEventListener('touchend',e=>{
    if(!start)return;
    const end=e.changedTouches[0],dx=end.clientX-start.clientX;
    if(Math.abs(dx)>48 && Math.abs(dx)>1.5*Math.abs(end.clientY-start.clientY))go(active+(dx<0?1:-1));
    start=null;
  },{passive:true});
  if('IntersectionObserver' in window){
  const deviceObserver=new IntersectionObserver(entries=>{if(entries.some(e=>e.isIntersecting)){rig.classList.add('revealed');deviceObserver.disconnect()}},{threshold:.24});
  deviceObserver.observe(rig);
  const seen=new IntersectionObserver(entries=>entries.forEach(e=>{
    if(!e.isIntersecting)return;
    if(e.target===demo)demo.classList.add('revealed');
    if(e.target===deck && active===0)count($('.s0 strong'),85,0,'%',$('.s0 .ring'));
    if(motion&&e.target.matches('.grid article')){
      e.target.animate([{translate:'0 8px',opacity:.8},{translate:'0 0',opacity:1}],{duration:360,easing:'cubic-bezier(.22,1,.36,1)'});
    }
    seen.unobserve(e.target);
  }),{threshold:.22});
  all('.grid article,.count,.showcase,.demo').forEach(el=>seen.observe(el));
  }
  // Local examples only. No student details or grades leave the page.
  all('[data-delta]').forEach(btn=>btn.onclick=()=>{
    const value=btn.dataset.delta, n=value==='reset'?85:100*(17+Number(value))/21;
    $('#percent').textContent=+n.toFixed(1)+'%';
    $('.lab .ring').style.setProperty('--value',n+'%');
    all('[data-delta]').forEach(b=>b.setAttribute('aria-pressed',String(b===btn&&value!=='reset')));
  });
  for(const scope of ['.library','.agenda']){
    const buttons=all(scope+' button'),panels=all(scope+' .files,'+scope+' .daily');
    buttons.forEach((btn,i)=>btn.onclick=()=>buttons.forEach((b,j)=>{
      b.setAttribute('aria-pressed',String(i===j));panels[j].hidden=i!==j;
    }));
  }
  // Directional navigation for a TV remote or keyboard. Range inputs retain left/right.
  const tv=matchMedia('(min-width:960px) and (pointer:none)').matches || /smart[- ]?tv|smarttv|hbbtv|tizen|web[o0]s|android tv|googletv|aft[a-z]|netcast|viera/i.test(navigator.userAgent);
  root.classList.toggle('tv',tv);
  let remoteMode=tv;
  if(tv){
    // Send the TV visitor to the large QR, leaving the release link in the download panel intact.
    const mainDownload=$('.copy .apk');
    mainDownload.href='#download';
    mainDownload.classList.remove('apk');
    const caption=$('span',mainDownload);
    caption.dataset.en='Scan to download';
    caption.dataset.hi='डाउनलोड के लिए स्कैन करें';
    caption.textContent=caption.dataset[root.lang];
    measure();
  }
  addEventListener('pointerdown',()=>{remoteMode=tv},{passive:true});
  const focusable='a[href],button:not([disabled]),summary,input[type=range]';
  const directions={ArrowUp:[0,-1],ArrowDown:[0,1],ArrowLeft:[-1,0],ArrowRight:[1,0]};
  function moveFocus(el){
    el.focus({preventScroll:true});
    const r=el.getBoundingClientRect();
    if(r.bottom>innerHeight-12 || r.top<$('.top').getBoundingClientRect().bottom+10){
      if(!el.closest('header'))el.scrollIntoView({block:'center',behavior:'instant'});
      else if(body.classList.contains('open'))el.scrollIntoView({block:'nearest'});
    }
  }
  document.addEventListener('keydown',e=>{
    if(phoneMode.matches)return;
    if(e.defaultPrevented||e.altKey||e.ctrlKey||e.metaKey||e.shiftKey)return;
    const el=document.activeElement;
    if((e.keyCode===10009||e.keyCode===461||e.key==='GoBack') && body.classList.contains('open')){
      e.preventDefault();menu(false);toggle.focus();return;
    }
    if(remoteMode&&e.key==='Enter'&&el.matches('input[type=range]')){
      e.preventDefault();moveFocus($('.library button'));return;
    }
    if(!directions[e.key])return;
    const [dx,dy]=directions[e.key];
    if(el.matches('input')&&dx)return;
    if(!remoteMode && dx && !el.matches('input'))remoteMode=true;
    if(!remoteMode)return;
    if(tv && dy===1 && el.closest('.controls')){
      e.preventDefault();moveFocus($('.lab button'));return;
    }
    if(tv && dy===-1 && el.closest('.lab')){
      e.preventDefault();moveFocus($('.chapters [aria-current=true]'));return;
    }
    const menuOpen=body.classList.contains('open');
    const limit=$('.top').getBoundingClientRect().bottom;
    const candidates=all(focusable,menuOpen?$('header'):document).filter(n=>
      n.tabIndex>=0 && !n.closest('[inert]') && !n.matches('.skip') &&
      n.getClientRects().length && getComputedStyle(n).visibility==='visible');
    const origin=el.getBoundingClientRect();
    if(!candidates.includes(el)||origin.bottom<0||origin.top>innerHeight){
      const first=candidates.find(n=>{const r=n.getBoundingClientRect();return !n.closest('header')&&r.top>limit&&r.bottom<innerHeight});
      e.preventDefault();moveFocus(first||$('.brand'));return;
    }
    // Navigation links remain accessible while scrolling. Prefer the controls in view.
    const cx=origin.left+origin.width/2, cy=origin.top+origin.height/2;
    let best=null,score=Infinity;
    for(const n of candidates){
      if(n===el)continue;
      const r=n.getBoundingClientRect();
      if(!n.closest('header') && r.bottom<=limit && el.closest('header'))continue;
      if(!dy && (r.bottom<origin.top-14 || r.top>origin.bottom+14))continue;
      if(dy && n.closest('header') && !el.closest('header') && scrollY>80 && !menuOpen)continue;
      const x=r.left+r.width/2-cx, y=r.top+r.height/2-cy;
      const forward=dx*x+dy*y,side=Math.abs(dx*y-dy*x);
      if(forward<5 || (dy && Math.abs(y)<(origin.height+r.height)*.38))continue;
      const cost=forward+side*1.35;
      if(cost<score){best=n;score=cost}
    }
    if(dy&&!menuOpen && !el.closest('header') &&
       (!best || Math.abs(best.getBoundingClientRect().top-origin.top)>innerHeight*.84)){
      e.preventDefault();
      const old=scrollY;
      scrollBy({top:dy*innerHeight*.68,behavior:'instant'});
      if(scrollY===old)moveFocus(dy>0?$('.foot a:last-child'):$('.brand'));
      else el.blur();
    }else if(best){
      e.preventDefault();moveFocus(best);
    }else if(menuOpen)e.preventDefault();
  });


  phoneMode.addEventListener('change',()=>{if(!phoneMode.matches){language(get('co-lang')==='hi'?'hi':'en');measure();}});
  document.addEventListener('campus:language',e=>{if(!phoneMode.matches){language(e.detail);measure();}});
  }
  phoneMode.addEventListener('change',startDesktop);
  startDesktop();
})();
