# AquaSentinel - lancement du projet (a placer dans le dossier Backend)
#   .\lancer.ps1            tout le projet
#   .\lancer.ps1 -Minimum   seulement ce qu'il faut pour Facturation
#   .\lancer.ps1 -Stop      arrete les services
param([switch]$Minimum, [switch]$Stop)

$Backend = $PSScriptRoot
$Ports = 8761, 8081, 8082, 8083, 8084, 8085, 8086, 8087, 9090

function Test-Port($Port) {
    [bool](Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue)
}

if ($Stop) {
    foreach ($p in $Ports) {
        Get-NetTCPConnection -LocalPort $p -State Listen -ErrorAction SilentlyContinue |
            ForEach-Object { Get-Process -Id $_.OwningProcess } |
            Where-Object { $_.ProcessName -eq "java" } |
            ForEach-Object { Stop-Process -Id $_.Id -Force; Write-Host "Arrete : port $p" }
    }
    return
}

# 1) Bases de donnees
if (-not (Test-Port 3307)) {
    Write-Host "MySQL n'ecoute pas sur 3307 : demarre-le dans XAMPP puis relance." -ForegroundColor Red
    return
}
docker info *> $null
if ($LASTEXITCODE -ne 0) {
    Write-Host "Docker Desktop n'est pas demarre." -ForegroundColor Red
    return
}
Set-Location $Backend
if ($Minimum) { docker compose up -d postgres } else { docker compose up -d postgres mongodb }
Set-Location "$Backend\service-consommation"
docker compose up -d
Set-Location $Backend

# 2) Services, l'un apres l'autre
function Start-Svc($Name, $Port, $Extra = "") {
    if (Test-Port $Port) {
        Write-Host "$Name : port $Port deja occupe, je ne le relance pas." -ForegroundColor Yellow
        return
    }
    Write-Host "Demarrage de $Name (port $Port)..."
    $cmd = "`$host.UI.RawUI.WindowTitle='AquaSentinel-$Name'; `$env:SERVER_PORT='$Port'; $Extra .\mvnw.cmd spring-boot:run"
    Start-Process powershell -WorkingDirectory "$Backend\$Name" -ArgumentList "-NoExit", "-Command", $cmd
    $t = 0
    while (-not (Test-Port $Port) -and $t -lt 180) { Start-Sleep 3; $t += 3 }
    if (Test-Port $Port) { Write-Host "$Name pret." -ForegroundColor Green }
    else { Write-Host "$Name ne repond pas : regarde sa fenetre." -ForegroundColor Red }
}

Start-Svc "serveur-eureka" 8761 "`$env:EUREKA_CLIENT_REGISTER_WITH_EUREKA='false'; `$env:EUREKA_CLIENT_FETCH_REGISTRY='false';"
Start-Svc "service-batiments" 8081
Start-Svc "service-consommation" 8083
Start-Svc "service-facturation" 8087
if (-not $Minimum) {
    Start-Svc "service-utilisateurs" 8082
    Start-Svc "service-detection-fuites" 8084
    Start-Svc "service-interventions" 8085
    Start-Svc "service-pieces-rechange" 8086
}
Start-Svc "passerelle-api" 9090

Write-Host "Eureka : http://localhost:8761   Gateway : http://localhost:9090"
Start-Process "http://localhost:8761"
