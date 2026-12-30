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
& (Join-Path $PSScriptRoot '..\scripts\Check-RC6.ps1')
& $exe version
if ($LASTEXITCODE -ne 0) { throw 'k6 version check failed.' }
Write-Host 'Localhost only. This creates 100 test owners and shops. Use disposable PostgreSQL and Redis.'
Write-Host 'Four groups of 25 sign in. Shared reads start at 4m15s and last 3 minutes.'
if ((Read-Host 'Type LOCAL to start') -cne 'LOCAL') { return }
$folder = Join-Path $PSScriptRoot ('results-' + (Get-Date -Format 'yyyyMMdd-HHmmss'))
New-Item -ItemType Directory -Path $folder -ErrorAction Stop | Out-Null
$csv = Join-Path $folder 'resources.csv'
$log = Join-Path $folder 'summary.txt'
$backend = Get-NetTCPConnection -LocalPort 8080 -State Listen | Select-Object -First 1 -ExpandProperty OwningProcess
Write-Host "Results folder: $folder"
$job = Start-Job -ArgumentList $csv,$backend -ScriptBlock {
    param($file,$backendId)
    $start = Get-Date
    $previous = $null
    $priorTime = $start
    while ($true) {
        $now = Get-Date
        $proc = Get-Process -Id $backendId -ErrorAction SilentlyContinue
        if (!$proc) {break}
        $cpu = $null
        if ($null -ne $previous) {
            $cpu = [math]::Round(100*($proc.CPU-$previous)/($now-$priorTime).TotalSeconds/[Environment]::ProcessorCount,2)
        }
        $previous = $proc.CPU
        $priorTime = $now
        $stats = @(docker stats --no-stream --format '{{.Name}} {{.CPUPerc}} {{.MemUsage}}' dk-rc6-localqa-postgres-1 dk-rc6-localqa-redis-1 2>$null)
        [pscustomobject]@{
            Time=$now.ToString('o')
            ElapsedSec=[int]($now-$start).TotalSeconds
            JavaHostCpuPct=$cpu
            JavaWorkingSetMB=[math]::Round($proc.WorkingSet64/1MB,1)
            Postgres=($stats -like '*postgres*') -join ' '
            Redis=($stats -like '*redis*') -join ' '
        } | Export-Csv -Path $file -Append -NoTypeInformation
        Start-Sleep -Seconds 5
    }
}
try {
    & $exe run --quiet (Join-Path $PSScriptRoot 'load100.js') | Tee-Object -FilePath $log
    $code = $LASTEXITCODE
} finally {
    Stop-Job -Job $job -ErrorAction SilentlyContinue
    Remove-Job -Job $job -Force -ErrorAction SilentlyContinue
    if (!(Test-Path $csv)) { Write-Warning 'No resource samples captured. Check Docker Desktop and Windows permissions.' }
    Write-Host "Results folder: $folder"
}
if ($code -ne 0) { throw "100-user test failed (exit $code). Review the first failure and thresholds." }
Write-Host '100-user test passed.'
