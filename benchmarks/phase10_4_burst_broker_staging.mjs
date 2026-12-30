// Temporary staging-only credential handoff. Deploy with SOAK_SEED and STAGING_ANON_KEY secret bindings,
// EXPECTED_SHA and EXPIRES_AT plain bindings. No production/service-role credentials.
const issuer='https://token.actions.githubusercontent.com';
const audience='campusone-staging-burst-20261230';
const ref='refs/heads/perf/phase10-bounded-backfill';
const repo='vibhansh0406/HNBGU_app';
function bytes(s){const x=s.replace(/-/g,'+').replace(/_/g,'/');return Uint8Array.from(atob(x.padEnd(Math.ceil(x.length/4)*4,'=')),c=>c.charCodeAt(0))}
function parse(s){return JSON.parse(new TextDecoder().decode(bytes(s)))}
function denied(){return new Response('Unauthorized',{status:401,headers:{'Cache-Control':'no-store'}})}
export default {async fetch(req,env){
 const u=new URL(req.url);if(u.pathname==='/health'&&req.method==='GET')return new Response('staging-only',{headers:{'Cache-Control':'no-store'}});
 if(u.pathname!=='/credentials'||req.method!=='POST')return new Response('Not found',{status:404});
 if(!Number.isFinite(Number(env.EXPIRES_AT))||Date.now()>=Number(env.EXPIRES_AT))return denied();
 const token=(req.headers.get('Authorization')||'').match(/^Bearer ([A-Za-z0-9_.-]+)$/)?.[1];
 if(!token||token.length>12000)return denied();
 try{
  const [h,p,s,...rest]=token.split('.');if(!s||rest.length)return denied();const head=parse(h),c=parse(p),now=Date.now()/1000;
  if(head.alg!=='RS256'||typeof head.kid!=='string'||c.iss!==issuer||c.aud!==audience||c.repository!==repo||c.repository_id!=='1434429397'||c.ref!==ref||c.sha!==env.EXPECTED_SHA||c.workflow_ref!==repo+'/.github/workflows/staging-burst.yml@'+ref||c.event_name!=='push'||!Number.isFinite(c.exp)||c.exp<=now||!Number.isFinite(c.iat)||c.iat>now+30||now-c.iat>600||c.nbf>now+30)return denied();
  const jwks=await fetch(issuer+'/.well-known/jwks',{redirect:'error'});if(!jwks.ok)return denied();
  const jwk=(await jwks.json()).keys.find(k=>k.kid===head.kid&&k.kty==='RSA'&&(!k.alg||k.alg==='RS256'));
  if(!jwk)return denied();
  const pub=await crypto.subtle.importKey('jwk',jwk,{name:'RSASSA-PKCS1-v1_5',hash:'SHA-256'},false,['verify']);
  if(!await crypto.subtle.verify('RSASSA-PKCS1-v1_5',pub,bytes(s),new TextEncoder().encode(h+'.'+p)))return denied();
  if(!/^[a-f0-9]{64}$/.test(env.SOAK_SEED||'')||!env.STAGING_ANON_KEY)return denied();
  return Response.json({seed:env.SOAK_SEED,key:env.STAGING_ANON_KEY},{headers:{'Cache-Control':'no-store, private','X-Content-Type-Options':'nosniff'}});
 }catch{return denied()}
}};
