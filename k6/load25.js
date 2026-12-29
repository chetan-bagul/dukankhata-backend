import http from 'k6/http';
import {check, sleep, fail} from 'k6';
import crypto from 'k6/crypto';
import {Trend, Counter} from 'k6/metrics';

const base = 'http://127.0.0.1:8080';
const api = base + '/api/v1';
const latency = new Trend('shop_read_ms', true);
const slow = new Counter('reads_at_least_500ms');
const nearSecond = new Counter('reads_at_least_900ms');
const endpoints = {
  'owner profile': new Trend('profile_ms',true),
  'shop': new Trend('shop_details_ms',true),
  'inventory summary': new Trend('inventory_ms',true),
  'dashboard': new Trend('dashboard_ms',true)
};
const finished = new Counter('finished_users');
const rounds = new Counter('completed_rounds');
export const options = {
  scenarios: {normal: {executor:'per-vu-iterations', vus:25, iterations:1, maxDuration:'7m'}},
  maxRedirects:0,
  summaryTrendStats:['avg','min','med','max','p(90)','p(95)','p(99)'],
  thresholds: {
    finished_users:['count==25'],
    checks:['rate==1'], http_req_failed:['rate==0'],
    shop_read_ms:['avg<300','p(95)<500'], completed_rounds:['count>=2500'],
    iterations:['count==25']
  }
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
  if(measured) {
    const ms = r.timings.duration;
    latency.add(ms);
    endpoints[name].add(ms);
    slow.add(ms >= 500 ? 1 : 0);
    nearSecond.add(ms >= 900 ? 1 : 0);
  }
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

export default function(){
  call('health',base+'/actuator/health');
  const email = 'qa'+crypto.sha256(crypto.randomBytes(16),'hex').slice(0,24)+'@example.test';
  const password = 'Qa!9'+crypto.sha256(crypto.randomBytes(32),'hex').slice(0,32);
  const token = csrf();
  call('register',api+'/auth/register',{email,password,name:'Load Owner'},token,()=>true);
  call('login',api+'/auth/login',{email,password},token,d=>d.sessionTimeout===900);
  const fresh = csrf();
  try {
    const shop = call('create shop',api+'/businesses',{name:'QA Tea Shop',businessType:'Retail'},fresh,d=>Number(d.id)>0);
    const root = api+'/businesses/'+shop.id;
    const until = Date.now()+300000;
    let count=0;
    while(Date.now()<until){
      call('owner profile',api+'/users/me',undefined,null,d=>d.email===email,true);
      call('shop',root,undefined,null,d=>d.id===shop.id,true);
      call('inventory summary',root+'/inventory/summary',undefined,null,d=>d!=null,true);
      call('dashboard',root+'/dashboard/summary',undefined,null,d=>d!=null && Number(d.salesPaise)===0,true);
      rounds.add(1); count++;
      sleep(1);
    }
    if(count>=100) finished.add(1);
  } finally {
    call('logout',api+'/auth/logout',{},fresh,()=>true);
  }
}
