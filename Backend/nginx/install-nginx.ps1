# ==========================================================
# Installe nginx (version portable) dans Backend/nginx/runtime
# A lancer une seule fois, ou apres suppression de runtime/.
# ==========================================================
$ErrorActionPreference = "Stop"

$version = "1.30.8"
$root    = Split-Path -Parent $MyInvocation.MyCommand.Path
$runtime = Join-Path $root "runtime"

if (Test-Path (Join-Path $runtime "nginx.exe")) {
    Write-Host "nginx est deja installe dans $runtime" -ForegroundColor Green
    & (Join-Path $runtime "nginx.exe") -v
    exit 0
}

$zip     = Join-Path $env:TEMP "nginx-$version.zip"
$url     = "https://nginx.org/download/nginx-$version.zip"
$extract = Join-Path $env:TEMP "nginx-extract-$version"

Write-Host "Telechargement de nginx $version..."
Invoke-WebRequest -Uri $url -OutFile $zip -TimeoutSec 120 -UseBasicParsing

Write-Host "Extraction..."
Remove-Item $extract -Recurse -Force -ErrorAction SilentlyContinue
Expand-Archive -Path $zip -DestinationPath $extract -Force

$src = Join-Path $extract "nginx-$version"
Remove-Item $runtime -Recurse -Force -ErrorAction SilentlyContinue
Copy-Item -Path $src -Destination $runtime -Recurse -Force

Write-Host "nginx installe dans $runtime" -ForegroundColor Green
& (Join-Path $runtime "nginx.exe") -v
