$ErrorActionPreference = 'Stop'
$health = Invoke-WebRequest -UseBasicParsing -Uri 'http://127.0.0.1:8080/actuator/health' -MaximumRedirection 0 -TimeoutSec 10
if ([int]$health.StatusCode -ne 200) { throw "Health endpoint returned HTTP $($health.StatusCode)." }
$server = ($health.Headers['Server'] -join '').Trim()
if ($server -cne 'DukaanKhata-RC6-LocalQA') {
    throw "Expected DukaanKhata-RC6-LocalQA. Received Server header '$server'. Check the running application."
}
# Windows PowerShell can return binary content for the Actuator vendor JSON media type.
$body = $health.Content
if ($body -is [byte[]]) {
    $body = [System.Text.Encoding]::UTF8.GetString($body)
}
if ($body -isnot [string]) { throw 'Unexpected health response format.' }
$payload = ConvertFrom-Json -InputObject $body -ErrorAction Stop
if ($payload.status -cne 'UP') { throw "RC6 health status was '$($payload.status)'. Expected UP." }
Write-Host 'Verified DukaanKhata-RC6-LocalQA | UP'
