# Run in a dedicated Windows PowerShell process. No permanent environment changes.
$ErrorActionPreference = 'Stop'
Push-Location $PSScriptRoot
$saved = @{}
$previousPath = $env:Path
$previousHome = $env:JAVA_HOME
try {
    if (Get-NetTCPConnection -State Listen -LocalPort 8080 -ErrorAction SilentlyContinue) {
        throw 'Port 8080 is occupied. Stop your previous backend first. No process was killed.'
    }
    $jdk = @('C:\Program Files\Java\jdk-25.0.3',$env:JAVA_HOME) + @(Get-ChildItem 'C:\Program Files\Java' -Directory -Filter 'jdk-25*' -ErrorAction SilentlyContinue | ForEach-Object { $_.FullName })
    $chosen = $false
    foreach ($homeDir in $jdk) {
        if ($homeDir -and (Test-Path "$homeDir\bin\javac.exe") -and (Test-Path "$homeDir\release")) {
            if (Select-String -Path "$homeDir\release" -Pattern '^JAVA_VERSION="25[."]' -Quiet) {
                $env:JAVA_HOME = $homeDir
                $env:Path = "$homeDir\bin;$previousPath"
                $chosen = $true
                break
            }
        }
    }
    if (!$chosen) { throw 'Install JDK 25 or point JAVA_HOME at its folder.' }
    foreach ($e in Get-ChildItem Env:) {
        if ($e.Name -match '^(SPRING_|REDIS_|DB_|DATABASE_|FLYWAY_|APP_|COOKIE_|SESSION_|SERVER_|MANAGEMENT_|JAVA_TOOL_OPTIONS$|JDK_JAVA_OPTIONS$|_JAVA_OPTIONS$)') {
            $saved[$e.Name] = $e.Value
            [Environment]::SetEnvironmentVariable($e.Name,$null,'Process')
        }
    }
    $env:DB_URL = 'jdbc:postgresql://127.0.0.1:15432/postgres'
    $env:DB_USERNAME = 'postgres'
    $env:DB_PASSWORD = 'localtest'
    $env:REDIS_HOST = '127.0.0.1'
    $env:REDIS_PORT = '16379'
    $env:REDIS_SSL = 'false'
    $env:REDIS_PASSWORD = ''
    Write-Host 'DukaanKhata RC6 | clean verify and disposable restore test'
    & .\scripts\Test-Release.ps1
    $jar = Join-Path $PSScriptRoot 'target\demo-0.0.1-RC6.jar'
    if (!(Test-Path $jar) -or !(Test-Path 'target\release-summary.txt')) { throw 'Missing RC6 release output.' }
    & .\scripts\Check-Package.ps1
    (Get-FileHash $jar -Algorithm SHA256).Hash | Set-Content target/rc6.sha256 -Encoding ASCII
    Get-FileHash $jar -Algorithm SHA256 | Format-List
    docker compose -p dk-rc6-localqa -f compose.inventory-test.yml up -d --wait
    if ($LASTEXITCODE -ne 0) { throw 'Could not start RC6 local containers.' }
    Write-Host 'Starting RC6 local QA on 127.0.0.1:8080. Keep this window open.'
    & "$env:JAVA_HOME\bin\java.exe" -jar $jar '--spring.config.location=classpath:/' '--spring.profiles.active=localqa' '--spring.data.redis.password=' '--spring.data.redis.username='
    if ($LASTEXITCODE -ne 0) { throw 'RC6 exited with an error. Inspect the first cause above.' }
} finally {
    foreach ($key in @('DB_URL','DB_USERNAME','DB_PASSWORD','REDIS_HOST','REDIS_PORT','REDIS_SSL','REDIS_PASSWORD')) {
        [Environment]::SetEnvironmentVariable($key,$null,'Process')
    }
    foreach ($key in $saved.Keys) { [Environment]::SetEnvironmentVariable($key,$saved[$key],'Process') }
    $env:Path = $previousPath
    $env:JAVA_HOME = $previousHome
    Pop-Location
}
