// Staging only. Set STAGING_PROJECT_REF, STAGING_SUPABASE_URL, STAGING_SUPABASE_ANON_KEY, TEST_USER_JWT, STAGING_PUBLIC_CACHE_URL.
// DURATION defaults to 120s; extended soak requires a sufficiently long-lived synthetic staging JWT. One identity, not 4,000 users.
import http from 'k6/http';
import {check} from 'k6';
import crypto from 'k6/crypto';
import { Counter, Trend } from 'k6/metrics';
import encoding from 'k6/encoding';
const ref=__ENV.STAGING_PROJECT_REF || '';
const url=(__ENV.STAGING_SUPABASE_URL || '').replace(/\/+$/,'');
const key=__ENV.STAGING_SUPABASE_ANON_KEY || '';
const token=__ENV.TEST_USER_JWT || '';
const edge=(__ENV.STAGING_PUBLIC_CACHE_URL || '').replace(/\/+$/,'');
const duration=__ENV.DURATION || '120s';
const seconds={'120s':120,'15m':900,'60m':3600,'120m':7200}[duration];
function claims(t) { try {return JSON.parse(encoding.b64decode(t.split('.')[1],'rawurl','s'))} catch {throw Error('invalid staging JWT')} }
if(!/^[a-z0-9]{20}$/.test(ref)||ref==='eorgwoncslexxzauziwi'||url!=='https://'+ref+'.supabase.co'||!/^https:\/\/campusone-public-cache-staging\.[a-z0-9-]+\.workers\.dev$/.test(edge)||!seconds) throw Error('isolated staging target and supported duration required');
const u=claims(token);
if(u.role!=='authenticated'||u.iss!==url+'/auth/v1'||u.exp<=Date.now()/1000+seconds+60) throw Error('staging student JWT must cover whole run plus 60 seconds');
if(!key.startsWith('sb_publishable_')){const k=claims(key);if(k.role!=='anon'||(k.ref&&k.ref!==ref))throw Error('staging public key only')}
const c={url,key,token};
const h={apikey:c.key,Authorization:'Bearer '+c.token,'Content-Type':'application/json','User-Agent':'curl/8.12.1'};
const scope=__ENV.TEST_SECTION_KEY || 'hnbgu_bsc_cs_sem3_secA';
const egress=new Trend('manifest_bytes'), fallback=new Counter('edge_fallbacks'), hydrated=new Counter('edge_hydrated');
export const options={scenarios:{auth:{executor:'constant-arrival-rate',rate:2,timeUnit:'1s',duration,preAllocatedVUs:32,maxVUs:48}},thresholds:{checks:['rate==1'],http_req_failed:['rate<0.01'],dropped_iterations:['count==0'],http_req_duration:['p(95)<1500'],'http_req_duration{endpoint:campusone_sync_fingerprint}':['p(95)<300'],'http_req_duration{endpoint:campusone_notice_manifest_v3}':['p(95)<500']},maxRedirects:0};
function rpc(name,body){return http.post(c.url+'/rest/v1/rpc/'+name,JSON.stringify(body),{headers:h,tags:{endpoint:name}})}
function hash(s){return crypto.sha256(s,'hex')}
let manifestHash=null;
export default function(){
 const f=rpc('campusone_sync_fingerprint',{p_section_key:scope,p_college_id:__ENV.TEST_COLLEGE_ID || 'hnbgu'});
 check(f,{'auth fingerprint 200':r=>r.status===200,'calendar fingerprint present':r=>{try{return !!r.json().academic_calendar}catch{return false}}});
 const m=rpc('campusone_notice_manifest_v3',{p_section:scope,p_known:{},p_manifest_hash:manifestHash});
 egress.add(m.body?.length||0);
 let v;try{v=m.json()}catch{}
 check(m,{'auth v3 200':r=>r.status===200,'valid manifest':()=>typeof v?.m==='string'&&v.m.length===64});
 if(!v?.m)return;
 if(v.unchanged===true){check(v,{'unchanged hash matches':()=>v.m===manifestHash});return}
 const refs=v.rows.filter(x=>typeof x==='object'&&x.edge_id);
 let edgeMap={}; if(refs.length){const e=http.get(edge+'/v1/public/notices',{headers:{'User-Agent':'curl/8.12.1'}});check(e,{'edge 200':r=>r.status===200});try{for(const row of e.json())edgeMap[row.id]=row}catch{}}
 let valid=true;
 for(const row of v.rows){let payload=row.v;if(row.edge_id){const e=edgeMap[row.edge_id]; if(e){payload=row.head+JSON.stringify(e.title)+',"body":'+JSON.stringify(e.body)+row.tail;} if(!payload||hash(payload)!==row.k){valid=false;break;} hydrated.add(1);} if(typeof payload!=='string'||hash(payload)!==row.k){valid=false;break;}}
 if(!valid){fallback.add(1);const b=rpc('campusone_notice_manifest_v2',{p_section:scope,p_known:{}});check(b,{'fallback 200':r=>r.status===200,'fallback digest matches':r=>{try{return r.json().m===v.m&&r.json().rows.every(x=>hash(x.v)===x.k)}catch{return false}}});}
 check(v,{'ordered digest matches':()=>hash(v.rows.map(x=>x.k).join(','))===v.m});manifestHash=v.m;
}
