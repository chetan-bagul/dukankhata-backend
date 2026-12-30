$ErrorActionPreference='Stop'
Add-Type -AssemblyName System.IO.Compression.FileSystem
$path=(Resolve-Path (Join-Path $PSScriptRoot '..\target\demo-0.0.1-RC6.jar')).Path
$zip=[System.IO.Compression.ZipFile]::OpenRead($path)
try {
    foreach ($lib in 'spring-boot-4.2.1','spring-core-7.1.1','spring-security-core-7.2.1','postgresql-42.7.15','tomcat-embed-core-11.0.30') {
        if ($null -eq $zip.GetEntry("BOOT-INF/lib/$lib.jar")) {throw "Unexpected dependency resolution. Missing $lib"}
    }
    Write-Host 'PASS five RC6 dependency version checks'
} finally {$zip.Dispose()}
