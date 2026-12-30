$ErrorActionPreference = 'Stop'
if ((Read-Host 'Stop the RC6 JVM with Ctrl+C first. Type REMOVE to discard RC6 test data') -cne 'REMOVE') { return }
docker compose -p dk-rc6-localqa -f (Join-Path $PSScriptRoot 'compose.inventory-test.yml') down
if ($LASTEXITCODE -ne 0) { throw 'Check Docker Desktop.' }
