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
Write-Host 'Localhost only. This creates 10 test owners and shops. Use disposable PostgreSQL and Redis.'
if ((Read-Host 'Type LOCAL to start') -cne 'LOCAL') { return }
& $exe run --quiet (Join-Path $PSScriptRoot 'load10.js')
if ($LASTEXITCODE -ne 0) { throw "10-user test failed (exit $LASTEXITCODE). Review the first failed check or threshold above." }
Write-Host '10-user test passed.'
