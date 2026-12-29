import http from 'k6/http';
import {check, fail, sleep} from 'k6';
import crypto from 'k6/crypto';
import {Counter} from 'k6/metrics';

const base='http://127.0.0.1:8080';
const api=base+'/api/v1';
const users=1;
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
    const path='/ingredient-costs/'+milk;
    let cfg=call('Default price',path);
    verify('Tracked milk uses average',cfg.method==='AVERAGE');
    function change(method,manualUnitCost){
      const rev=cfg.costingRevision;
      cfg=call(method,path,{method,manualUnitCost,revision:rev},'PUT');
      verify('Saved '+method,cfg.method===method && cfg.costingRevision===rev+1);
    }
    change('MANUAL',60);
    const production={requestId:uid(),productionDate:date,productId:tea,batchCount:1,actualServings:80,expectedRecipeVersion:recipe.version};
    const batch=call('Make batch','/production',production);
    amount('Manual recipe paise',batch.totalCostPaise,18000);
    amount('Stock valuation paise',batch.ingredients[0].stockCostPaise,15000);
    verify('Replay same batch',batch.id>0 && call('Replay','/production',production).id===batch.id);
    stock(20,9000);
    change('ZERO');
    const previous=call('Saved batch','/production/'+batch.id);
    amount('Historic recipe value',previous.ingredients[0].recipeCostPaise,18000);
    verify('Historic method',previous.ingredients[0].costingMethod==='MANUAL');
    call('Reverse batch','/production/'+batch.id+'/cancel',{reason:'RC6 test reversal'});
    stock(20,12000);
    change('AVERAGE');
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
    change('MANUAL',75);
    const report=call('Dashboard','/dashboard/summary?from='+date+'&to='+date);
    amount('Saved COGS after price change',report.costPaise,21250);
    amount('Profit after reversal',report.profitPaise,84750);
    done.add(1);
  }finally{
    root=api;
    call('Logout','/auth/logout',{});
  }
}
