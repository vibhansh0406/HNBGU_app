(() => {
  'use strict';
  const $=(q,parent=document)=>parent.querySelector(q);
  const all=(q,parent=document)=>[...parent.querySelectorAll(q)];
  const root=document.documentElement, titleEn=document.title, titleHi=root.dataset.titleHi;
  const mode=document.body.dataset.page, review=mode==='review', form=$('form');
  const started=Date.now();
  let current=0, sending=false, lang='en', receipt='';
  const phrases=all('[data-hi]'), fields=all('[data-placeholder]');
  for(const el of phrases)el.dataset.en=el.textContent;
  for(const el of fields)el.dataset.en=el.placeholder;
  const tr=(en,hi)=>lang==='hi'?hi:en;
  const get=k=>{try{return localStorage.getItem(k)}catch{return null}};
  const chosen=name=>$('input[name="'+name+'"]:checked');
  const team=()=>!review && chosen('interest') && !$('#early').checked;
  const pages=()=>all('.step').filter(el=>el.id!=='teamFields'||team());
  const rating=()=>Number(chosen('overallRating')?.value||0);
  const ratings=[['',''],['Poor','खराब'],['Fair','ठीक-ठाक'],['Good','अच्छा'],['Very good','बहुत अच्छा'],['Excellent','बेहतरीन']];
  function stars(n){
    if(!review)return;
    all('.stars label').forEach((el,i)=>el.classList.toggle('filled',i<n));
    $('#ratingLabel').textContent=n?n+'/5 · '+tr(...ratings[n]):'';
  }
  function action(){
    $('#actionText').textContent=sending?tr('Sending…','भेज रहे हैं…'):current===pages().length-1?
      (review?tr('Submit review','रिव्यू भेजें'):tr('Submit application','फ़ॉर्म भेजें')):tr('Continue','आगे बढ़ें');
  }
  const status=$('.message');
  function message(text='',bad=false){
    status.textContent=text;
    status.classList.toggle('error',bad);
  }
  function display(focus=false){
    const steps=pages();
    if(!review){
      all('input,select,textarea',$('#teamFields')).forEach(el=>el.disabled=!team());
    }
    current=Math.min(current,steps.length-1);
    document.body.dataset.currentStep=String(current+1);
    all('.step').forEach(el=>el.hidden=el!==steps[current]);
    $('.back').hidden=!current;
    $('#step').textContent=tr('Step '+(current+1)+' of '+steps.length,'चरण '+(current+1)+' / '+steps.length);
    $('.track').replaceChildren(...steps.map((_,i)=>{
      const el=document.createElement('i');
      if(i<=current)el.className='on';
      return el;
    }));
    stars(rating());action();
    if(focus){
      message();
      $('h2',steps[current]).focus({preventScroll:true});
      if(form.getBoundingClientRect().top<0 || form.getBoundingClientRect().bottom>innerHeight)
        form.scrollIntoView({block:'start',behavior:'instant'});
    }
  }
  function showReceipt(){
    const card=$('#receipt');
    if(!card)return;
    const confirmed=receipt==='review'||receipt==='join';
    card.hidden=false;
    card.dataset.state=confirmed?'confirmed':'empty';
    $('.success',card).hidden=!confirmed;
    $('h1, h2',card).textContent=!confirmed?tr('Submission receipt','सबमिशन रसीद'):
      receipt==='review'?tr('Thanks for your review.','रिव्यू के लिए धन्यवाद।'):tr('Application received.','फ़ॉर्म मिल गया।');
    $('p',card).textContent=!confirmed?tr('No recent submission was found','कोई हालिया सबमिशन नहीं मिला'):
      receipt==='review'?tr('Your feedback has reached the CampusOne team.','तुम्हारी राय CampusOne टीम को मिल गई है।'):
      tr('Thanks for sharing your interest. Look out for updates from CampusOne.','जुड़ने के लिए धन्यवाद। CampusOne के अगले अपडेट पर नज़र रखो।');
    all('[data-receipt-actions]',card).forEach(el=>{el.hidden=el.dataset.receiptActions!==(confirmed?'confirmed':'empty')});
    const alt=$('.receipt-alt',card);
    if(alt)alt.hidden=!confirmed;
  }
  function translate(next){
    lang=next==='hi'?'hi':'en';
    root.lang=lang;
    document.title=lang==='hi'&&titleHi?titleHi:titleEn;
    phrases.forEach(el=>el.textContent=el.dataset[lang]);
    fields.forEach(el=>el.placeholder=lang==='hi'?el.dataset.placeholder:el.dataset.en);
    all('.lang button').forEach(el=>el.setAttribute('aria-pressed',String(el.lang===lang)));
    if(form && !form.hidden){display();if(!sending)message()}
    else showReceipt();
    try{localStorage.setItem('co-lang',lang)}catch{}
  }
  all('.lang button').forEach(el=>el.onclick=()=>translate(el.lang));
  if(form)form.hidden=false;
  if(mode==='submitted'){
    try{
      receipt=sessionStorage.getItem('co-receipt');
      sessionStorage.removeItem('co-receipt');
      if(receipt)history.replaceState({receipt},'',location.href);
      else receipt=history.state?.receipt;
    }catch{}
  }
  translate(get('co-lang'));
  if(!form)return;
  $('.back').onclick=()=>{if(!sending&&current>0){current--;display(true)}};
  for(const el of all('.stars label')){
    el.onpointerenter=()=>stars(Number($('input',el).value));
    el.onpointerleave=()=>stars(rating());
  }
  form.onchange=e=>{
    const el=e.target;
    if(el.name==='experience' && el.checked){
      if(el.id==='noneExperience')all('[name=experience]:not(#noneExperience)').forEach(x=>x.checked=false);
      else $('#noneExperience').checked=false;
    }
    if(el.name==='interest')display();
    if(el.name==='overallRating')stars(rating());
  };
  form.oninput=e=>{
    const el=e.target;
    all('[aria-invalid=true]').forEach(n=>n.removeAttribute('aria-invalid'));
    if(!sending)message();
    if(el.matches('textarea'))el.nextElementSibling.textContent=el.value.length+' / '+el.maxLength;
  };
  const emailPattern=/^[A-Z0-9.!#$%&'*+/=?^_`{|}~-]+@[A-Z0-9](?:[A-Z0-9-]{0,61}[A-Z0-9])?(?:\.[A-Z0-9](?:[A-Z0-9-]{0,61}[A-Z0-9])?)*\.[A-Z]{2,}$/i;
  function normalize(value){
    value=value.trim();
    if(emailPattern.test(value))return value.toLowerCase();
    const digits=value.replace(/[ ().-]/g,'');
    const match=digits.match(/^(?:\+?91)?([6-9]\d{9})$/);
    return match?'+91'+match[1]:'';
  }
  function fail(el,txt){
    const index=pages().indexOf(el.closest('.step'));
    if(index!==current){current=index;display()}
    message(txt,true);
    el.setAttribute('aria-invalid','true');
    el.focus({preventScroll:true});
    const target=el.closest('fieldset,.field,.roles')||el;
    if(target.getBoundingClientRect().top<0||target.getBoundingClientRect().bottom>innerHeight)target.scrollIntoView({block:'center'});
    return false;
  }
  const prompts={
    interest:['Select how you’d like to join.','बताओ कि कैसे जुड़ना चाहोगे।'],
    overallRating:['Select a star rating.','स्टार रेटिंग चुनो।'],
    useAfterLaunch:['Tell us if you would keep using the app.','बताओ कि आगे भी ऐप इस्तेमाल करोगे या नहीं।'],
    name:['Enter your name.','अपना नाम लिखो।'],
    course:['Enter your course.','अपना कोर्स लिखो।'],
    year:['Select your year.','अपना वर्ष चुनो।'],
    email:['Enter your Early Access email address.','सही अर्ली एक्सेस ईमेल लिखो।'],
    contact:['Enter an email or a 10-digit Indian mobile number.','ईमेल या 10 अंकों का सही भारतीय मोबाइल नंबर लिखो।']
  };
  function valid(step){
    for(const el of all('[required]',step)){
      if(!el.validity.valid || !el.value.trim() || (el.id==='contact'&&!normalize(el.value)) ||
        (el.id==='email'&&!emailPattern.test(el.value.trim())))return fail(el,tr(...prompts[el.name]));
    }
    return true;
  }
  function payload(){
    const data=new FormData(form),v=k=>String(data.get(k)||'').trim();
    const common={name:v('name'),website:v('website'),formStartedAt:started};
    return review?{...common,email:v('email'),appVersion:v('appVersion'),deviceModel:v('deviceModel'),
      overallRating:rating(),sectionsTested:data.getAll('sectionsTested'),bugs:v('bugs'),suggestions:v('suggestions'),
      whatWorked:v('whatWorked'),useAfterLaunch:v('useAfterLaunch')}:
      {...common,course:v('course'),year:v('year'),interest:v('interest'),problems:data.getAll('experience'),
       contributions:data.getAll('contribution'),availability:v('availability'),note:v('note'),contact:normalize(v('contact'))};
  }

  // ============ Google Sheets delivery ============
  // Submissions go to Supabase (via /api/submit, /api/app-review). A
  // time-driven Apps Script (syncCampusOneFromSupabase) pulls new Supabase
  // rows into Google Sheets every 5 minutes and the existing mailer sends the
  // access email. The direct Apps Script web-app POST is left disabled: the
  // deployment currently answers with Google's "unable to open the file"
  // page, so it is not a reliable delivery path. Empty URL = skip.
  const APPS_SCRIPT_URL = '';
  const EA_WEBHOOK_SECRET = 'ea_sk_live_campusone_early_access_2026';
  const AR_WEBHOOK_SECRET = 'ar_sk_live_campusone_app_review_2026';

  // Auto version detection from same-origin proxy (auto-evolve)
  const VERSION_API = '/api/version';
  const VERSION_CACHE_KEY = 'co-app-version';
  const VERSION_CACHE_TTL = 60 * 60 * 1000; // 60 minutes

  let latestVersion = null;
  let latestApkUrl = null;

  async function fetchLatestVersion() {
    try {
      const cached = get(VERSION_CACHE_KEY);
      if (cached) {
        try {
          const parsed = JSON.parse(cached);
          if (parsed && parsed.ts && Date.now() - parsed.ts < VERSION_CACHE_TTL) {
            latestVersion = parsed.version;
            latestApkUrl = parsed.apkUrl;
            updateDownloadLinks();
            return parsed;
          }
        } catch {}
      }
      const res = await fetch(VERSION_API, { cache: 'no-store' });
      if (!res.ok) return null;
      const data = await res.json();
      if (data.status !== 'success') return null;
      latestVersion = data.version || '';
      latestApkUrl = data.apkUrl || '';
      try {
        localStorage.setItem(VERSION_CACHE_KEY, JSON.stringify({ ts: Date.now(), version: latestVersion, apkUrl: latestApkUrl }));
      } catch {}
      updateDownloadLinks();
      return data;
    } catch {
      return null;
    }
  }

  function updateDownloadLinks() {
    if (!latestApkUrl) return;
    // Update all GitHub release download links on the page
    all('a[href*="github.com/vibhansh0406/HNBGU_app/releases"]').forEach(el => {
      el.href = latestApkUrl;
    });
    // Update version text badges
    all('.app-version, [data-app-version]').forEach(el => {
      if (latestVersion) el.textContent = latestVersion.replace(/^v/, '');
    });
  }

  function buildAppsScriptPayload(body) {
    const isReview = body.appVersion !== undefined;
    const payload = {
      action: isReview ? 'app_review' : 'early_access',
      webhookSecret: isReview ? AR_WEBHOOK_SECRET : EA_WEBHOOK_SECRET,
      ...body
    };

    if (isReview) {
      // App Review mapping — website has one star rating, map to all four
      const r = body.overallRating || 0;
      payload.overallRating = r;
      payload.easeRating = r;
      payload.designRating = r;
      payload.performanceRating = r;
      payload.sectionsTested = Array.isArray(body.sectionsTested) ? body.sectionsTested : [];
      payload.followUpConsent = body.useAfterLaunch === 'Yes';
      payload.osVersion = ''; // website doesn't collect Android version separately
    } else {
      // Early Access mapping — split contact into email/phone
      const contact = body.contact || '';
      if (contact.includes('@')) {
        payload.email = contact;
        payload.phone = '';
      } else {
        payload.email = '';
        payload.phone = contact;
      }
      payload.authenticated = false;
      payload.emailVerified = false;
      payload.college = body.course || ''; // website uses course as college
    }
    return payload;
  }

  // Apps Script web apps reject programmatic fetch/sendBeacon POSTs with a
  // Google "protected page", and they never answer CORS preflights. The
  // reliable path is a real form navigation: we submit a hidden form into a
  // hidden iframe. Apps Script reads the fields from e.parameter and runs
  // doPost, while the page itself never leaves.
  function submitToAppsScript(body) {
    if (!APPS_SCRIPT_URL || APPS_SCRIPT_URL.includes('YOUR_DEPLOYMENT_ID')) {
      return { skipped: true };
    }
    const payload = buildAppsScriptPayload(body);
    try {
      let frame = document.getElementById('fx-as-frame');
      if (!frame) {
        frame = document.createElement('iframe');
        frame.id = 'fx-as-frame';
        frame.name = 'fx-as-frame';
        frame.style.cssText = 'position:absolute;width:0;height:0;border:0;visibility:hidden';
        frame.setAttribute('aria-hidden', 'true');
        frame.tabIndex = -1;
        document.body.appendChild(frame);
      }
      const form = document.createElement('form');
      form.method = 'POST';
      form.action = APPS_SCRIPT_URL;
      form.target = 'fx-as-frame';
      form.style.display = 'none';
      for (const key of Object.keys(payload)) {
        const value = payload[key];
        if (value === undefined || value === null) continue;
        const input = document.createElement('input');
        input.type = 'hidden';
        input.name = key;
        input.value = Array.isArray(value) ? JSON.stringify(value) : String(value);
        form.appendChild(input);
      }
      document.body.appendChild(form);
      form.submit();
      setTimeout(() => { try { form.remove(); } catch {} }, 4000);
      return { status: 'sent' };
    } catch (e) {
      return { status: 'error', message: String(e) };
    }
  }
  // ============ End Apps Script Integration ============

  function busy(state){
    sending=state;
    form.setAttribute('aria-busy',String(state));
    all('.actions button').forEach(el=>el.disabled=state);
    all('.step').forEach(el=>el.inert=state);
    action();
  }
  form.onsubmit=async event=>{
    event.preventDefault();
    if(sending || !valid(pages()[current]))return;
    if(current<pages().length-1){current++;display(true);return}
    if(!pages().every(valid))return;
    const body=payload();
    if(body.website||Date.now()-started<1400){message(tr('Please check your answers and try again.','जवाब जाँचकर दोबारा कोशिश करो।'),true);return}
    busy(true);message(tr('Sending your response…','जवाब भेज रहे हैं…'));
    const controller=new AbortController();
    const slow=setTimeout(()=>message(tr('Still waiting for confirmation. Please keep this page open.','पुष्टि का इंतज़ार है। पेज खुला रखो।')),5000);
    const stop=setTimeout(()=>controller.abort(),35000);
    let confirmed=false;
    try{
      // Auto-evolve: fetch latest version before submitting
      await fetchLatestVersion();

      // Submit to Supabase (existing backend)
      const response=await fetch(form.action,{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(body),signal:controller.signal});
      const result=await response.json().catch(()=>null);

      // Also submit to Google Apps Script (auto email + Sheets)
      const asBody = { ...body, appVersion: latestVersion || body.appVersion || '' };
      const asResult = await submitToAppsScript(asBody);

      if(response.status===409||result?.status==='duplicate'){
        message(review?tr('A review already exists for this email.','इस ईमेल का रिव्यू पहले ही मिल चुका है।'):tr('This email or phone number has already been used.','यह ईमेल या नंबर पहले ही इस्तेमाल हो चुका है।'),true);
      }else if(response.ok&&result?.status==='success'){
        confirmed=true;
        form.reset();
        try{sessionStorage.setItem('co-receipt',mode);location.replace('/submitted.html')}
        catch{form.hidden=true;receipt=mode;showReceipt();$('#receipt h2').focus()}
      }else{
        message(typeof result?.message==='string'&&result.message.length<320&&result.message||tr('Could not confirm submission. Please check your details and try again.','पुष्टि नहीं मिली। जानकारी जाँचकर दोबारा कोशिश करो।'),true);
      }
    }catch{
      message(tr('No confirmation received. Check your connection. Your answers are still here.','पुष्टि नहीं मिली। इंटरनेट कनेक्शन जाँचो। तुम्हारे जवाब यहीं हैं।'),true);
    }finally{
      clearTimeout(slow);clearTimeout(stop);
      if(!confirmed)busy(false);
    }
  };

  // Initialize version detection on page load (non-blocking)
  fetchLatestVersion();

})();
