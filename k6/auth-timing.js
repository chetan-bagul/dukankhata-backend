import http from 'k6/http';
import {check, sleep, fail} from 'k6';
import crypto from 'k6/crypto';
import {Trend, Counter} from 'k6/metrics';

const base = 'http://127.0.0.1:8080';
const api = base + '/api/v1';
const finished=new Counter('completed_owners');
const endpoints={};
for(const label of ['register','login']) for(const n of [1,2]) endpoints[label+n]=new Trend(label+'_group_'+n+'_ms',true);
export const options={
  scenarios:{auth:{executor:'per-vu-iterations',vus:50,iterations:1,maxDuration:'150s'}},
  maxRedirects:0,
  summaryTrendStats:['avg','min','med','max','p(95)'],
  thresholds:{checks:['rate==1'],http_req_failed:['rate==0'],completed_owners:['count==50']}
};
function call(name, url, payload, token, validate = d => d != null, measured = false) {
  const headers = {Accept:'application/json'};
  if(token) headers['X-CSRF-TOKEN'] = token;
  const params = {headers,timeout:'8s',tags:{name}};
  let r;
  if(payload === undefined) r = http.get(url,params);
  else {
    headers['Content-Type']='application/json';
    r = http.post(url, JSON.stringify(payload),params);
  }
  if(name==='register'||name==='login') endpoints[name+(__VU<=25?1:2)].add(r.timings.duration);
  let body, ok = false;
  try {
    body = r.json();
    ok = name === 'health' ? r.status===200 && body.status==='UP' && r.headers.Server==='DukaanKhata-RC6-LocalQA' :
      (r.status===200 || r.status===201) && body.success===true && validate(body.data);
  } catch (_) { ok=false; }
  if(!check(r,{[name]:()=>!!ok})) fail(name+' failed (HTTP '+r.status+'). Check local server, test configuration and rate limits.');
  return body.data;
}
function csrf(){
  return call('csrf',api+'/auth/csrf',undefined,null,d=>!!d.token && d.headerName.toLowerCase()==='x-csrf-token').token;
}

export function setup(){ return {start: Date.now()}; }
function waitUntil(t) {
  const delay = t - Date.now();
  if(delay>0) sleep(delay/1000);
}
export default function(data){
  // Two 25-owner cohorts. Registration and login limits stay enabled.
  waitUntil(data.start + Math.floor((__VU-1)/25)*75000);
  call('health',base+'/actuator/health');
  const email = 'qa'+crypto.sha256(crypto.randomBytes(16),'hex').slice(0,24)+'@example.test';
  const password = 'Qa!9'+crypto.sha256(crypto.randomBytes(32),'hex').slice(0,32);
  const token = csrf();
  call('register',api+'/auth/register',{email,password,name:'Load Owner'},token,()=>true);
  call('login',api+'/auth/login',{email,password},token,d=>d.sessionTimeout===900);
  const fresh = csrf();
  try {
    const shop = call('create shop',api+'/businesses',{name:'QA Tea Shop',businessType:'Retail'},fresh,d=>Number(d.id)>0);
    call('read shop',api+'/businesses/'+shop.id,undefined,null,d=>d.id===shop.id);
  } finally {
    call('logout',api+'/auth/logout',{},fresh,()=>true);
  }
  finished.add(1);
}
