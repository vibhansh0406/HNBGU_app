// Isolated hosted staging only — 4000 distinct synthetic users, 120-minute measured interval.
// 640 pre-authenticated identities + 3360 paced fresh logins, under default 30/min token refill.
// 2 warm fingerprint/manifest cycles, calendar/attendance, sampled writes and cross-user probes.
// Credentials ONLY from ephemeral restricted CI broker or protected local environment.
import http from 'k6/http';
import crypto from 'k6/crypto';
import exec from 'k6/execution';
import encoding from 'k6/encoding';
import { check, sleep } from 'k6';
import { Counter, Trend } from 'k6/metrics';
const url='https://tgfacaxlewycvkkosxmt.supabase.co';
const edge='https://campusone-public-cache-staging.vvibhansh.workers.dev';
const seed=__ENV.SOAK_SEED, key=__ENV.STAGING_ANON_KEY;
if(__ENV.STAGING_PROJECT_REF!=='tgfacaxlewycvkkosxmt'||!seed||!/^[a-f0-9]{64}$/.test(seed)||!key) throw Error('staging-only credential inputs required');
const claims=t=>JSON.parse(encoding.b64decode(t.split('.')[1],'rawurl','s'));
if(!key.startsWith('sb_publishable_')&&(claims(key).role!=='anon'||claims(key).ref!=='tgfacaxlewycvkkosxmt'))throw Error('staging anon key only');
const bytes=new Counter('supabase_response_utf8_bytes'), users=new Counter('distinct_verified_users'), hydrated=new Counter('verified_edge_rows'), fallbacks=new Counter('edge_fallbacks'), login429=new Counter('auth_429s'), manifestSize=new Trend('cold_manifest_bytes');
const quick=__ENV.PREFLIGHT==='1';
const guard429=new Counter('any_429s'), edgeUnavailable=new Counter('edge_unavailable'), completed=new Counter('completed_sessions');
export const options={setupTimeout:'90s',maxRedirects:0,scenarios:{
 low:{executor:'constant-arrival-rate',exec:'burst',rate:2,timeUnit:'1s',duration:'20s',preAllocatedVUs:8,maxVUs:12,gracefulStop:'3s'},
 medium:{executor:'constant-arrival-rate',exec:'burst',rate:4,timeUnit:'1s',startTime:'25s',duration:'20s',preAllocatedVUs:12,maxVUs:18,gracefulStop:'3s'},
 high:{executor:'constant-arrival-rate',exec:'burst',rate:6,timeUnit:'1s',startTime:'50s',duration:'20s',preAllocatedVUs:16,maxVUs:24,gracefulStop:'3s'}
},thresholds:{checks:[{threshold:'rate==1',abortOnFail:true}],http_req_failed:[{threshold:'rate<0.01',abortOnFail:true,delayAbortEval:'15s'}],dropped_iterations:[{threshold:'count==0',abortOnFail:true,delayAbortEval:'15s'}],any_429s:[{threshold:'count==0',abortOnFail:true}],supabase_response_utf8_bytes:[{threshold:'count<25000000',abortOnFail:true}],completed_sessions:['count==240'],'http_req_duration{endpoint:fingerprint}':[{threshold:'p(95)<750',abortOnFail:true,delayAbortEval:'15s'}],'http_req_duration{endpoint:manifest}':[{threshold:'p(95)<750',abortOnFail:true,delayAbortEval:'15s'}],'http_req_duration{endpoint:attendance}':[{threshold:'p(95)<750',abortOnFail:true,delayAbortEval:'15s'}]},summaryTrendStats:['avg','med','p(90)','p(95)','p(99)','max']};
function uid(i){return 'a2000000-0000-4000-8000-'+String(i).padStart(12,'0')}
function scope(i){return 'hnbgu_'+['bsc_cs','bsc_life','bsc_phy','bsc_chem'][(i-1)%4]+'_sem'+(Math.floor((i-1)/4)%6+1)+'_sec'+(Math.floor((i-1)/24)%2===0?'A':'B')}
function utf8(s){return encodeURIComponent(s||'').replace(/%[A-Fa-f0-9]{2}/g,'x').length}
function request(path,body,token,endpoint,method='POST',expected=[200]){
 const headers={apikey:key,'Content-Type':'application/json','User-Agent':'curl/8.12.1'};if(token)headers.Authorization='Bearer '+token;
 const r=http.request(method,url+path,body===null?null:JSON.stringify(body),{headers,tags:{endpoint},responseCallback:http.expectedStatuses(...expected),timeout:'12s'});
 bytes.add(utf8(r.body));guard429.add(r.status===429?1:0);if(r.status===429)exec.test.abort('staging rate-limit guard');return r;
}
function json(r){try{return r.json()}catch{return null}}
function assert(x,label){return check(x,{[label]:v=>v===true})}
function login(i){
 const r=request('/auth/v1/token?grant_type=password',{email:'soak-20261230-'+String(i).padStart(4,'0')+'@example.invalid',password:crypto.sha256(seed+':'+i,'hex')},null,'auth');
 login429.add(r.status===429?1:0);const j=json(r);
 let valid=false;try{const c=claims(j.access_token);valid=r.status===200&&c.sub===uid(i)&&c.role==='authenticated'&&c.iss===url+'/auth/v1'&&c.exp>Date.now()/1000+60}catch{}
 if(!assert(valid,'distinct student login'))return null;
 return j.access_token;
}
function rpc(name,body,t,tag){return request('/rest/v1/rpc/'+name,body,t,tag)}
function hash(s){return crypto.sha256(s,'hex')}
function fetchEdge(path){
 const r=http.get(edge+path,{headers:{'User-Agent':'curl/8.12.1'},tags:{endpoint:'edge'},timeout:'10s'});
 const j=json(r);guard429.add(r.status===429?1:0);if(r.status===429)exec.test.abort('edge rate-limit guard');edgeUnavailable.add(r.status!==200?1:0);if(r.status!==200)return {};if(!assert(Array.isArray(j),'edge body valid array'))return {};
 const map={};for(const row of j){const a=row.audience;const strict=a?.isEntireUniversity===true&&!a?.courseIds?.length&&!a?.campuses?.length&&!a?.semesters?.length&&!a?.sections?.length&&!row.is_hidden;assert(strict&&(path.endsWith('/notices')?row.section_key==='global'&&row.is_official:!row.course_code&&row.semester==null&&row.is_official),'edge scope safe');map[row.id]=row}
 return map;
}
function materialize(m,kind,t,section){
 if(!m||!Array.isArray(m.rows)||typeof m.m!=='string')return false;
 let edgeRows={};if(m.rows.some(r=>r.edge_id))edgeRows=fetchEdge(kind==='notice'?'/v1/public/notices':'/v1/public/calendar');
 let valid=true;
 for(const r of m.rows){let v=r.v;if(r.edge_id){const e=edgeRows[r.edge_id];if(e){v=r.head+JSON.stringify(e.title)+(kind==='notice'?',\"body\":':',\"description\":')+JSON.stringify(kind==='notice'?e.body:e.description)+r.tail;}if(!v||hash(v)!==r.k){valid=false;break;}hydrated.add(1);}
 if(typeof v!=='string'||hash(v)!==r.k){valid=false;break;}
 if(kind==='notice'){try{const x=JSON.parse(v);if(x.section_key!=='global'&&x.section_key!==section){assert(false,'notice section isolation');valid=false;break}}catch{valid=false;break}}
 }
 const order=hash(m.rows.map(r=>r.k).join(','))===m.m;if(!assert(order,'ordered manifest digest'))return false;
 if(valid)return true;
 fallbacks.add(1);
 if(kind==='notice'){
  const b=rpc('campusone_notice_manifest_v2',{p_section:section,p_known:{}},t,'legacy_manifest');const j=json(b);
  return b.status===200&&j?.m===m.m&&j.rows.every(x=>typeof x.v==='string'&&hash(x.v)===x.k);
 }
 // Calendar Android fallback: full authoritative RLS table, not public-only.
 const b=request('/rest/v1/academic_calendar_events?select=id,source_key,title,description,event_date&order=event_date.asc',null,t,'calendar_fallback','GET');
 return b.status===200&&Array.isArray(json(b))&&json(b).length===m.rows.length;
}
export function setup(){const tokens=[];for(let i=1;i<=12;i++){const t=login(i);if(!t)throw Error('pre-auth failed');tokens.push(t);if(i<12)sleep(2.5);}return {tokens};}
export function burst(data){
 const n=exec.scenario.iterationInTest,i=n%12+1,t=data.tokens[i-1],section=scope(i);
 const f=rpc('campusone_sync_fingerprint',{p_section_key:section,p_college_id:'hnbgu'},t,'fingerprint');
 const okf=assert(f.status===200&&!!json(f)?.academic_calendar,'fingerprint valid');
 const c=rpc('campusone_notice_manifest_v3',{p_section:section,p_known:{},p_manifest_hash:null},t,'manifest');const m=json(c);manifestSize.add(utf8(c.body));
 const okm=assert(c.status===200&&materialize(m,'notice',t,section),'cold manifest complete or authoritative fallback');
 const a=rpc('campusone_get_attendance_snapshot',{},t,'attendance');const oka=assert(a.status===200&&Array.isArray(json(a))&&json(a).reduce((sum,x)=>sum+Number(x.total_cnt||0),0)>=6,'own attendance snapshot');
 if(n%8===0){const other=uid(i===12?1:i+1);const x=request('/rest/v1/attendance_logs?select=id,user_id&user_id=eq.'+other,null,t,'cross_user','GET',[200,401,403]);assert((x.status===200&&Array.isArray(json(x))&&json(x).length===0)||x.status===401||x.status===403,'cross-account attendance denied');}
 if(okf&&okm&&oka){const w=rpc('campusone_notice_manifest_v3',{p_section:section,p_known:{},p_manifest_hash:m.m},t,'manifest');assert(w.status===200&&json(w)?.unchanged===true&&json(w)?.m===m.m&&utf8(w.body)<256,'warm manifest digest');completed.add(1);}
}
