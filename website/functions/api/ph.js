// GET /api/ph — serves the PostHog loader (when POSTHOG_KEY is configured) plus
// the first-party pageview beacon to the owner's Telegram. Loaded by every page.
const POSTHOG_LOADER = (key, host) =>
  `!function(t,e){var o,n,p,r;e.__SV||(window.posthog=e,e._i=[],e.init=function(i,s,a){function g(t,e){var o=e.split(".");2==o.length&&(t=t[o[0]],e=o[1]),t[e]=function(){t.push([e].concat(Array.prototype.slice.call(arguments,0)))}}(p=t.createElement("script")).type="text/javascript",p.async=!0,p.src=s.api_host.replace(".i.posthog.com","-assets.i.posthog.com")+"/static/array.js",(r=t.getElementsByTagName("script")[0]).parentNode.insertBefore(p,r);var u=e;for(void 0!==a?u=e[a]=[]:a="posthog",u.people=u.people||[],u.toString=function(t){var e="posthog";return"posthog"!==a&&(e+="."+a),t||(e+=" (stub)"),e},u.people.toString=function(){return u.toString(1)+".people (stub)"},o="init capture register register_once unregister opt_out_capturing has_opted_out_capturing opt_in_capturing reset isFeatureEnabled onFeatureFlags getFeatureFlag getFeatureFlagPayload reloadFeatureFlags group updateEarlyAccessFeatureEnrollment getEarlyAccessFeatures getActiveMatchingSurveys getSurveys getNextSurveyStep onSessionId setPersonProperties".split(" "),n=0;n<o.length;n++)g(u,o[n]);e._i.push([i,s,a])},e.__SV=1)}(document,window.posthog||[]);
posthog.init(${JSON.stringify(key)},{api_host:${JSON.stringify(host)},defaults:'2025-05-24',capture_pageview:true,capture_pageleave:true,capture_performance:{web_vitals:true}});`;

const BEACON = `try{var tz='',langs='',sl='',dv=0;try{tz=Intl.DateTimeFormat().resolvedOptions().timeZone||''}catch(e){}try{langs=(navigator.languages||[]).join(',')}catch(e){}try{sl=localStorage.getItem('co-lang')||''}catch(e){}try{dv=(parseInt(localStorage.getItem('co-pv')||'0',10)||0)+1;localStorage.setItem('co-pv',String(dv))}catch(e){}var c=navigator.connection||navigator.mozConnection||navigator.webkitConnection||{};var sent=0;var go=function(model,pv,bat,chr){if(sent)return;sent=1;fetch('/api/pv',{method:'POST',headers:{'content-type':'application/json'},body:JSON.stringify({path:location.pathname+location.search,ref:document.referrer,lang:navigator.language||'',langs:langs,tz:tz,sl:sl,dv:dv,vw:innerWidth,vh:innerHeight,sw:screen.width,sh:screen.height,dpr:window.devicePixelRatio||1,touch:(navigator.maxTouchPoints||0)>0,cores:navigator.hardwareConcurrency||0,mem:navigator.deviceMemory||0,net:c.effectiveType||'',down:c.downlink||0,rtt:c.rtt||0,save:c.saveData?1:0,model:model||'',pv:pv||'',bat:bat||0,chr:chr?1:0}),keepalive:true}).catch(function(){})};var hp=null,bp=null;try{if(navigator.userAgentData&&navigator.userAgentData.getHighEntropyValues)hp=navigator.userAgentData.getHighEntropyValues(['model','platformVersion'])}catch(e){}try{if(navigator.getBattery)bp=navigator.getBattery()}catch(e){}if(hp||bp){Promise.all([hp?hp.catch(function(){return{}}):{},bp?bp.catch(function(){return null}):null]).then(function(r){var h=r[0]||{},b=r[1];go(h.model,h.platformVersion,b?Math.round(b.level*100):0,!!(b&&b.charging))});setTimeout(function(){go('','',0,0)},700)}else go('','',0,0)}catch(e){}`;

export async function onRequestGet(context) {
  const { env } = context;
  const key = env.POSTHOG_KEY || '';
  const host = env.POSTHOG_HOST || 'https://us.i.posthog.com';
  const headers = {
    'content-type': 'application/javascript; charset=utf-8',
    'cache-control': 'no-store',
  };
  const loader = key ? POSTHOG_LOADER(key, host) : '';
  return new Response(`${loader}\n${BEACON}`, { headers });
}
