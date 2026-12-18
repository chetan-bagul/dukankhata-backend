param(
    [Parameter(Mandatory = $true)]
    [string]$ProjectRoot
)
$ErrorActionPreference = "Stop"
$ProjectRoot = (Resolve-Path $ProjectRoot).Path

if (-not (Test-Path (Join-Path $ProjectRoot "pom.xml"))) {
    throw "ProjectRoot must contain pom.xml."
}
$service = Join-Path $ProjectRoot "src/main/java/com/dukanKhataBackend/demo/modules/inventory/service/InventoryService.java"
if (-not (Test-Path $service)) {
    throw "Part 12.8 InventoryService.java is missing. Complete Part 12.8 first."
}
$manifest = Get-Content (Join-Path $PSScriptRoot "patch-manifest.json") -Raw | ConvertFrom-Json
foreach ($item in $manifest) {
    $source = Join-Path $PSScriptRoot $item.path
    $target = Join-Path $ProjectRoot $item.path
    if ((Get-FileHash $source -Algorithm SHA256).Hash -ine $item.updatedSha256) {
        throw "Invalid patch checksum: $($item.path)"
    }
    if ((Test-Path $target) -and ((Get-FileHash $target -Algorithm SHA256).Hash -ine $item.updatedSha256)) {
        throw "Existing different file detected; compare and merge manually: $($item.path)"
    }
}
foreach ($item in $manifest) {
    $source = Join-Path $PSScriptRoot $item.path
    $target = Join-Path $ProjectRoot $item.path
    if (-not (Test-Path $target)) {
        New-Item -ItemType Directory -Force -Path (Split-Path $target) | Out-Null
        Copy-Item $source $target
    }
    if ((Get-FileHash $target -Algorithm SHA256).Hash -ine $item.updatedSha256) {
        throw "Post-copy verification failed: $($item.path)"
    }
    Write-Host "VERIFIED: $($item.path)" -ForegroundColor Green
}
Write-Host "Part 12.9 added. Existing files were not replaced. Compile and test before committing."
