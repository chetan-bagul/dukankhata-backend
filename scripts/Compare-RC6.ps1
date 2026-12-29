param([string]$K6Folder = (Join-Path (Get-Location).Path 'k6'))
$ErrorActionPreference='Stop'
if (!(Test-Path -LiteralPath $K6Folder -PathType Container)) { throw 'Run from DukaanKhata-RC6 or supply -K6Folder.' }
function Get-DockerValue([string]$Line,[string]$Metric) {
    if ($Line -match '([0-9.]+)%\s+([0-9.]+)([KMGT]?i?B)') {
        if ($Metric -eq 'CPU') { return [double]$Matches[1] }
        $factors=@{B=1;KiB=1024;MiB=1048576;GiB=1073741824;TiB=1099511627776;KB=1000;MB=1000000;GB=1000000000;TB=1000000000000}
        return ([double]$Matches[2]*$factors[$Matches[3]]/1048576)
    }
}
function Get-Peak($Rows,[string]$Field) {
    $nums=@(foreach ($row in $Rows) {
        if ($null -ne $row.$Field -and "$($row.$Field)" -ne '') { [double]$row.$Field }
    })
    if ($nums.Count -eq 0) { return 'n/a' }
    return [math]::Round(($nums | Measure-Object -Maximum).Maximum,2)
}
$lines=@(
    'RC6 | observed sample peaks. Timing is approximate relative to monitor startup.'
    'Java CPU is host-normalized. Docker CPU is per container and may exceed 100%.'
    'Memory is MiB. Java working set is not heap usage. Missing measurements show n/a.'
)
$dirs=@(Get-ChildItem -LiteralPath $K6Folder -Directory -Filter 'results-*' | Sort-Object Name)
if (!$dirs.Count) { throw 'No k6 results folders found. Run from the RC6 project root.' }
foreach ($dir in $dirs) {
    $lines += ''
    $lines += $dir.Name
    $csv=Join-Path $dir.FullName 'resources.csv'
    if (!(Test-Path -LiteralPath $csv)) { $lines+='Missing resources.csv'; continue }
    $rows=@(foreach ($r in (Import-Csv -LiteralPath $csv)) {
        if ($r.ElapsedSec -notmatch '^\d+$') { continue }
        [pscustomobject]@{
            Sec=[int]$r.ElapsedSec
            JavaCPU=([string]$r.JavaHostCpuPct).Replace(',','.')
            JavaMB=([string]$r.JavaWorkingSetMB).Replace(',','.')
            PgCPU=Get-DockerValue $r.Postgres CPU
            PgMB=Get-DockerValue $r.Postgres Memory
            RedisCPU=Get-DockerValue $r.Redis CPU
            RedisMB=Get-DockerValue $r.Redis Memory
        }
    })
    if (!$rows.Count) { $lines+='No valid samples'; continue }
    $lines+="Last sample at $($rows[-1].Sec)s"
    foreach ($window in @('All','Setup 0-254s','Second group 70-105s','Reads 255-435s')) {
        $part=@($rows | Where-Object {
            ($window -eq 'All') -or ($window -like 'Setup*' -and $_.Sec -lt 255) -or
            ($window -like 'Second*' -and $_.Sec -ge 70 -and $_.Sec -le 105) -or
            ($window -like 'Reads*' -and $_.Sec -ge 255 -and $_.Sec -le 435)
        })
        $lines+="$window | samples=$($part.Count)"
        if ($part.Count) {
            $values=foreach ($field in 'JavaCPU','JavaMB','PgCPU','PgMB','RedisCPU','RedisMB') {
                "$field=$(Get-Peak $part $field)"
            }
            $lines+=($values -join '  ')
        }
    }
    $lines+='Samples around the earlier timeout window (seconds, Java CPU, Java MiB, PostgreSQL CPU, Redis CPU)'
    foreach ($r in $rows) {
        if ($r.Sec -ge 70 -and $r.Sec -le 105) { $lines+=("$($r.Sec), $($r.JavaCPU), $($r.JavaMB), $($r.PgCPU), $($r.RedisCPU)") }
    }
}
$out=Join-Path $K6Folder ('RC6-Comparison-'+(Get-Date -Format 'yyyyMMdd-HHmmss')+'.txt')
$lines | Set-Content -LiteralPath $out -Encoding UTF8
$lines
Write-Host "Report saved to $out"
