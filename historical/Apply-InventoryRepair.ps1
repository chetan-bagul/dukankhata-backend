param(
    [Parameter(Mandatory = $true)]
    [string]$ProjectRoot
)

$ErrorActionPreference = "Stop"
$ProjectRoot = (Resolve-Path $ProjectRoot).Path

if (-not (Test-Path (Join-Path $ProjectRoot "pom.xml"))) {
    throw "ProjectRoot must point to your backend folder containing pom.xml."
}

$manifest = Get-Content (Join-Path $PSScriptRoot "patch-manifest.json") -Raw | ConvertFrom-Json

# Verify all files before modifying anything.
foreach ($entry in $manifest) {
    $source = Join-Path $PSScriptRoot $entry.path
    $target = Join-Path $ProjectRoot $entry.path
    if ((Get-FileHash $source -Algorithm SHA256).Hash -ine $entry.updatedSha256) {
        throw "Patch file failed integrity check: $($entry.path)"
    }
    if (Test-Path $target) {
        $existingHash = (Get-FileHash $target -Algorithm SHA256).Hash
        if ($existingHash -ieq $entry.updatedSha256) { continue }
        if (-not $entry.originalSha256 -or $existingHash -ine $entry.originalSha256) {
            throw "Different local file detected. Compare and merge manually: $($entry.path)"
        }
    } elseif ($entry.originalSha256) {
        throw "Expected original file missing: $($entry.path)"
    }
}

$backup = Join-Path ([System.IO.Path]::GetTempPath()) ("DukaanKhata-InventoryRepair-backup-" + [guid]::NewGuid())
New-Item -ItemType Directory -Path $backup -Force | Out-Null

foreach ($entry in $manifest) {
    $source = Join-Path $PSScriptRoot $entry.path
    $target = Join-Path $ProjectRoot $entry.path
    if (Test-Path $target) {
        if ((Get-FileHash $target -Algorithm SHA256).Hash -ieq $entry.updatedSha256) { continue }
        $backupFile = Join-Path $backup $entry.path
        New-Item -ItemType Directory -Path (Split-Path $backupFile) -Force | Out-Null
        Copy-Item $target $backupFile
    }
    New-Item -ItemType Directory -Path (Split-Path $target) -Force | Out-Null
    Copy-Item $source $target -Force
    if ((Get-FileHash $target -Algorithm SHA256).Hash -ine $entry.updatedSha256) {
        throw "Post-copy validation failed: $($entry.path). Backup folder: $backup"
    }
    Write-Host "APPLIED: $($entry.path)" -ForegroundColor Green
}
Write-Host "Backup folder: $backup" -ForegroundColor Cyan
Write-Host "Patch applied. Run Maven compilation, tests and startup verification next."
