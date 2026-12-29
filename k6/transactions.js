import http from 'k6/http';
import {check, fail, sleep} from 'k6';
import crypto from 'k6/crypto';
import {Counter} from 'k6/metrics';

const base='http://127.0.0.1:8080';
const api=base+'/api/v1';
const users=__ENV.DK_MODE==='five'?5:1;
const done=new Counter('shops_reconciled');
export const options={
  scenarios:{business:{executor:'per-vu-iterations',vus:users,iterations:1,maxDuration:'3m'}},
  maxRedirects:0,
  thresholds:{checks:['rate==1'],http_req_failed:['rate==0'],shops_reconciled:['count=='+users]}
};
function uid(){
  const a=crypto.sha256(crypto.randomBytes(32),'hex');
  return [a.slice(0,8),a.slice(8,12),'4'+a.slice(13,16),'a'+a.slice(17,20),a.slice(20,32)].join('-');
}
function verify(label,pass){
  if(!check(pass,{[label]:v=>!!v})) fail('Shop '+__VU+' failed: '+label);
}
function amount(label,value,target){
  verify(label+' expected '+target+', received '+String(value),value!=null && Number(value)===target);
}
export default function(){
  sleep((__VU-1)*0.5);
  const date=new Date(Date.now()+19800000).toISOString().slice(0,10);
  let token='',root=api;
  function params(name){
    const headers={Accept:'application/json','Content-Type':'application/json'};
    if(token) headers['X-CSRF-TOKEN']=token;
    return {headers,timeout:'8s',tags:{name}};
  }
  function call(label,path,body,method){
    const resp=http.request(method||(body?'POST':'GET'),root+path,body?JSON.stringify(body):null,params(label));
    let j;try{j=resp.json();}catch(e){}
    verify(label+' HTTP '+resp.status,(resp.status===200||resp.status===201)&&j&&j.success===true);
    return j.data;
  }
  const health=http.get(base+'/actuator/health',params('health'));
  verify('RC6 local QA only',health.status===200 && health.headers.Server==='DukaanKhata-RC6-LocalQA' && health.json().status==='UP');
  token=call('CSRF','/auth/csrf').token;
  const email=uid()+'@example.test',password='Test!8'+uid();
  call('Register','/auth/register',{email,password,name:'Transaction QA'});
  call('Login','/auth/login',{email,password});
  token=call('Refresh CSRF','/auth/csrf').token;
  try{
    const shop=call('Create shop','/businesses',{name:'Tea shop QA',businessType:'Retail'});
    root=api+'/businesses/'+shop.id;
    const bottle=call('Bottle','/products',{name:'Water bottle',trackingType:'QUANTITY_BASED',sellingUnit:'piece',sellingPrice:10}).id;
    const tea=call('Tea','/products',{name:'Tea',trackingType:'BATCH_BASED',sellingUnit:'cup',sellingPrice:12}).id;
    const milk=call('Milk','/ingredients',{name:'Milk',baseUnit:'ML'}).id;
    const m='/inventory/ingredients/'+milk,b='/inventory/products/'+bottle;
    call('Track milk',m+'/tracking',{inventoryTrackingEnabled:true,openingStock:{quantity:0,totalCost:0}},'PATCH');
    const recipe=call('Save recipe','/products/'+tea+'/recipes',{batchUnit:'jar',outputMode:'FIXED_YIELD',lossMode:'NONE',servingsPerBatch:80,ingredients:[{ingredientId:milk,quantity:3000,measurementUnit:'ML'}]});
    const invoice={requestId:uid(),purchaseDate:date,supplierName:'Local QA',items:[
      {itemType:'PRODUCT',itemId:bottle,quantity:20,unit:'PIECE',lineTotalPaise:12500},
      {itemType:'INGREDIENT',itemId:milk,quantity:12,unit:'LITRE',lineTotalPaise:60000}]};
    const purchase=call('Purchase','/purchases',invoice);
    amount('Purchase expense paise',purchase.expense.amountPaise,72500);
    verify('Invoice replay same ID',purchase.id>0 && call('Replay invoice','/purchases',invoice).id===purchase.id);
    function stock(n,ml){
      amount('Bottle count',call('Read bottles',b).currentQuantity,n);
      amount('Milk ml',call('Read milk',m).currentQuantity,ml);
    }
    stock(20,12000);
    const day={requestId:uid(),businessDate:date,expectedDailyRevision:0,
      production:[{productId:tea,batchCount:1,actualServings:80,actualSoldServings:80,expectedRecipeVersion:recipe.version}],
      sales:[{productId:bottle,quantity:10}],cashPaise:60000,upiPaise:46000,creditGivenPaise:0,creditReceivedPaise:0};
    const preview=call('Preview day','/day-entries/preview',day);
    amount('Preview COGS',preview.cogsPaise,21250);
    const saved=call('Record day','/day-entries',day);
    amount('Sales paise',saved.reportedSalesPaise,106000);
    amount('Saved COGS',saved.cogsPaise,21250);
    verify('Day replay same ID',saved.id>0 && call('Replay day','/day-entries',day).id===saved.id);
    stock(10,9000);
    const cat=call('Expense category','/expenses/categories',{name:'QA supplies'});
    const expense={categoryId:cat.id,expenseDate:date,name:'Transport',amountPaise:800,requestId:uid()};
    const old=call('Create expense','/expenses',expense);
    const path='/expenses/'+old.id;
    const edits=['A','B'].map(letter=>({...expense,name:'Transport '+letter,requestId:uid(),amountPaise:1000,expectedVersion:old.version}));
    http.setResponseCallback(http.expectedStatuses(200,409));
    const responses=http.batch(edits.map(edit=>({method:'PUT',url:root+path,body:JSON.stringify(edit),
      params:params('Concurrent edit')})));
    http.setResponseCallback(http.expectedStatuses({min:200,max:299}));
    const winner=responses.findIndex(r=>r.status===200);
    verify('One update and one conflict ('+responses.map(r=>r.status).join(',')+')',
      winner>=0 && responses[1-winner].status===409 && responses[winner].json().success===true);
    const current=call('Read winning edit',path);
    verify('Winner retained',current.name===edits[winner].name);
    amount('Single version increment',current.version,Number(old.version)+1);
    amount('Final expense',current.amountPaise,1000);
    const customer=call('Create customer','/customers',{requestId:uid(),name:'Test Customer',phone:'9000000000',openingBalancePaise:0});
    const customerPath='/customers/'+customer.id;
    function balance(expected){
      const row=call('Customer summary','/customers/summary?size=20').content[0];
      verify('Correct customer',row.id===customer.id);
      amount('Outstanding paise',row.balancePaise,expected);
    }
    call('Advance',customerPath+'/credits',{date,requestId:uid(),items:[],cashAdvancePaise:2000});
    balance(2000);
    call('Partial repayment',customerPath+'/payments',{date,requestId:uid(),amountPaise:1200,paymentMethod:'UPI'});
    balance(800);
    const report=call('Dashboard','/dashboard/summary?from='+date+'&to='+date);
    amount('Dashboard sales',report.salesPaise,106000);
    amount('Dashboard COGS',report.costPaise,21250);
    amount('Operating expense',report.operatingPaise,1000);
    amount('Profit paise',report.profitPaise,83750);
    done.add(1);
  }finally{
    root=api;
    call('Logout','/auth/logout',{});
  }
}
