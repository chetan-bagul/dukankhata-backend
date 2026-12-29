$root = (Get-Location).Path
if (!(Test-Path -LiteralPath (Join-Path $root 'scripts\Check-RC6.ps1'))) {throw 'Run from your DukaanKhata-RC6 project root.'}
$ErrorActionPreference = 'Stop'
$command = Get-Command k6.exe -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1
$exe = $command.Source
if (-not $exe) {
    $paths = @("$env:ProgramFiles\k6\k6.exe", "${env:ProgramFiles(x86)}\k6\k6.exe", "$env:LOCALAPPDATA\Programs\k6\k6.exe")
    foreach ($scope in 'Machine','User') {
        foreach ($folder in ([Environment]::GetEnvironmentVariable('Path',$scope) -split ';')) {
            if ($folder -match '\\k6\\?$') { $paths += "$folder\k6.exe" }
        }
    }
    $exe = $paths | Where-Object { Test-Path -LiteralPath $_ -PathType Leaf } | Select-Object -First 1
}
if (-not $exe) { throw 'Cannot locate k6.exe. Restart the terminal or IDE, then run winget list --id GrafanaLabs.k6' }
& (Join-Path $root 'scripts\Check-RC6.ps1')
& $exe version
if ($LASTEXITCODE -ne 0) { throw 'k6 version check failed.' }
$backend = Get-NetTCPConnection -LocalPort 8080 -State Listen | Select-Object -First 1 -ExpandProperty OwningProcess
$proc = Get-Process -Id $backend
if ($proc.ProcessName -ne 'java') {throw 'Expected the local RC6 Java process on port 8080.'}
Write-Host 'RC6 local only. Creates 25 owners and shops on disposable QA data. Reads for 30 minutes. Run alone.'
if ((Read-Host 'Type LOCAL to start') -cne 'LOCAL') {return}
$folder=Join-Path $root ('k6\soak-'+(Get-Date -Format 'yyyyMMdd-HHmmss'))
New-Item -ItemType Directory -Path $folder | Out-Null
Write-Host "Results: $folder"
$report=Join-Path $folder 'soak-report.txt'
$summary=Join-Path $folder 'summary.txt'
$issues=Join-Path $folder 'errors.txt'
$script=Join-Path $folder 'soak.js'
$source=@'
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
  scenarios: {normal: {executor:'per-vu-iterations', vus:25, iterations:1, maxDuration:'33m'}},
  maxRedirects:0,
  summaryTrendStats:['avg','min','med','max','p(90)','p(95)','p(99)'],
  thresholds: {
    finished_users:['count==25'],
    checks:['rate==1'], http_req_failed:['rate==0'],
    shop_read_ms:['avg<300','p(95)<500'], completed_rounds:['count>=15000'],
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
    const until = Date.now()+1800000;
    let count=0;
    while(Date.now()<until){
      call('owner profile',api+'/users/me',undefined,null,d=>d.email===email,true);
      call('shop',root,undefined,null,d=>d.id===shop.id,true);
      call('inventory summary',root+'/inventory/summary',undefined,null,d=>d!=null,true);
      call('dashboard',root+'/dashboard/summary',undefined,null,d=>d!=null && Number(d.salesPaise)===0,true);
      rounds.add(1); count++;
      sleep(1);
    }
    if(count>=600) finished.add(1);
  } finally {
    call('logout',api+'/auth/logout',{},fresh,()=>true);
  }
}

'@
[IO.File]::WriteAllText($script,$source,(New-Object System.Text.UTF8Encoding($false)))
'Seconds | Java CPU pct of host | Working set MiB | Private MiB | Docker CPU and memory' | Set-Content $report -Encoding UTF8
$samples=0
$dockerSamples=0
$clock=[Diagnostics.Stopwatch]::StartNew()
$previous=$proc.CPU
$last=0
# Own the process handle. Drain both pipes concurrently while sampling Java.
$info = New-Object System.Diagnostics.ProcessStartInfo
$info.FileName = $exe
$info.Arguments = 'run --quiet --no-color "' + $script + '"'
$info.UseShellExecute = $false
$info.CreateNoWindow = $true
$info.RedirectStandardOutput = $true
$info.RedirectStandardError = $true
$info.StandardOutputEncoding = [Text.Encoding]::UTF8
$info.StandardErrorEncoding = [Text.Encoding]::UTF8
$run = New-Object System.Diagnostics.Process
$run.StartInfo = $info
try {
    if (!$run.Start()) { throw 'Could not start k6.' }
    $stdout = $run.StandardOutput.ReadToEndAsync()
    $stderr = $run.StandardError.ReadToEndAsync()
    try {
        while (!$run.HasExited) {
            $stats='Docker sample unavailable'
            try {
                $rows=@(& docker stats --no-stream --format '{{.Name}} {{.CPUPerc}} {{.MemUsage}}' dk-rc6-localqa-postgres-1 dk-rc6-localqa-redis-1 2>$null)
                if ($LASTEXITCODE -eq 0 -and $rows.Count -eq 2) {
                    $stats=$rows -join ' | '
                    $dockerSamples++
                }
            } catch {}
            $proc.Refresh()
            $t=$clock.Elapsed.TotalSeconds
            $cpu=[math]::Round(100*($proc.CPU-$previous)/(($t-$last)*[Environment]::ProcessorCount),1)
            $previous=$proc.CPU
            $last=$t
            $line='{0:F1} | {1} | {2} | {3} | {4}' -f $t,$cpu,[math]::Round($proc.WorkingSet64/1MB,1),[math]::Round($proc.PrivateMemorySize64/1MB,1),$stats
            Add-Content $report $line -Encoding UTF8
            Write-Host $line
            $samples++
            if ($run.WaitForExit(28000)) {break}
        }
    } catch {Add-Content $report 'Sampling interrupted. Review the k6 summary.' -Encoding UTF8; Write-Warning 'Sampling interrupted. Waiting for k6.'}
    $run.WaitForExit()
    $code = $run.ExitCode
    $outputText = $stdout.GetAwaiter().GetResult()
    $errorText = $stderr.GetAwaiter().GetResult()
} finally {
    $run.Dispose()
}
[IO.File]::WriteAllText($summary,$outputText,[Text.Encoding]::UTF8)
[IO.File]::WriteAllText($issues,$errorText,[Text.Encoding]::UTF8)
Write-Host $outputText
Add-Content -Path $report -Value $outputText -Encoding UTF8
Write-Host "Aggregate report: $report"
if ($null -eq $code) {throw 'Exit status unavailable. Inspect summary.txt and errors.txt.'}
Add-Content -Path $report -Value "k6 exit code: $code" -Encoding UTF8
Write-Host "k6 exit code: $code"
if ($code -ne 0) {throw "k6 exited with code $code. Inspect $issues locally."}
if ([string]::IsNullOrWhiteSpace($outputText)) {throw 'Missing summary. Inspect the local k6 logs.'}
Write-Host 'k6 soak thresholds passed.'
Write-Host "Java samples $samples / Docker samples $dockerSamples"
if ($samples -lt 50 -or $dockerSamples -lt 50) {Write-Warning 'Incomplete monitoring. Review sample coverage.'}
& (Join-Path $root 'scripts\Check-RC6.ps1')
