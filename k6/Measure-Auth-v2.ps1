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
$backend = Get-NetTCPConnection -LocalPort 8080 -State Listen | Select-Object -First 1 -ExpandProperty OwningProcess
$proc = Get-Process -Id $backend
if ($proc.ProcessName -ne 'java') {throw 'Expected the local RC6 Java process on port 8080.'}
$tool = Join-Path (Split-Path $proc.Path) 'jcmd.exe'
if (!(Test-Path $tool)) {throw 'Use the full JDK 25 for the running backend.'}
Write-Host 'Creates 50 disposable owners and shops in two groups, 75 seconds apart. No other tests should run.'
if ((Read-Host 'Type LOCAL to start') -cne 'LOCAL') {return}
$folder=Join-Path $PSScriptRoot ('auth-'+(Get-Date -Format 'yyyyMMdd-HHmmss'))
New-Item -ItemType Directory -Path $folder | Out-Null
$report=Join-Path $folder 'auth-report.txt'
$summary=Join-Path $folder 'summary.txt'
$issues=Join-Path $folder 'errors.txt'
$script=Join-Path $PSScriptRoot 'auth-timing.js'
'Seconds,JavaHostCpuPct,JavaWorkingSetMiB,BCryptThreads,HikariBorrowWaitThreads,PostgresSocketReadThreads' | Set-Content $report -Encoding UTF8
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
            $now=$clock.Elapsed.TotalSeconds
            if ($now -gt 25 -and $now -lt 72) {Start-Sleep -Seconds 1; continue}
            $raw=(& $tool $backend Thread.print 2>&1 | Out-String)
            if ($LASTEXITCODE -ne 0 -or $raw -notmatch 'java.lang.Thread.State') {throw 'Thread sampling unavailable.'}
            $threads=$raw -split '(?m)^"'
            $hash=@($threads | Where-Object {$_ -match 'bcrypt\.BCrypt\.'}).Count
            $wait=@($threads | Where-Object {$_ -match 'hikari\.util\.ConcurrentBag\.borrow' -and $_ -match 'WAITING'}).Count
            $pg=@($threads | Where-Object {$_ -match 'org\.postgresql\.' -and $_ -match 'Socket.*read|Socket.*Read|PGStream.receive'}).Count
            $proc.Refresh()
            $t=$clock.Elapsed.TotalSeconds
            $cpu=[math]::Round(100*($proc.CPU-$previous)/(($t-$last)*[Environment]::ProcessorCount),1)
            $previous=$proc.CPU
            $last=$t
            $line='{0:F2},{1},{2},{3},{4},{5}' -f $t,$cpu,[math]::Round($proc.WorkingSet64/1MB),$hash,$wait,$pg
            Add-Content $report $line -Encoding UTF8
            Write-Host $line
            Start-Sleep -Milliseconds 650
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
Write-Host 'Authentication test completed successfully.'
