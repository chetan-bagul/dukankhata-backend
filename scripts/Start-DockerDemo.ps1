$ErrorActionPreference='Stop'
Push-Location (Join-Path $PSScriptRoot '..')
try {
    $jar='target/demo-0.0.1-RC6.jar'
    if (!(Test-Path $jar) -or !(Test-Path 'target/release-summary.txt')) {throw 'Run Start-LocalQA.ps1 first.'}
    if ((Get-FileHash $jar).Hash -ne (Get-Content 'target/rc6.sha256' -Raw).Trim()) {throw 'JAR differs from tested build.'}
    if (Get-NetTCPConnection -State Listen -LocalPort 18080 -ErrorAction SilentlyContinue) {throw 'Port 18080 in use. Check existing demo.'}
    docker compose -f compose.demo.yml up --build -d
    if ($LASTEXITCODE -ne 0) {throw 'Docker build or startup failed.'}
    for ($n=0;$n -lt 60;$n++) {
        Start-Sleep -Seconds 2
        try {
            $resp=Invoke-WebRequest -UseBasicParsing -TimeoutSec 3 -MaximumRedirection 0 -Uri http://127.0.0.1:18080/actuator/health
            $body=$resp.Content
            if ($body -is [byte[]]) {$body=[Text.Encoding]::UTF8.GetString($body)}
            if (($resp.Headers['Server'] -join '') -ceq 'DukaanKhata-RC6-LocalQA' -and ($body|ConvertFrom-Json).status -eq 'UP') {
                Write-Host 'PASS RC6 Docker demo UP on 127.0.0.1:18080'
                return
            }
        } catch {}
    }
    throw 'Check docker compose -f compose.demo.yml logs --tail 60 api'
} finally {Pop-Location}
