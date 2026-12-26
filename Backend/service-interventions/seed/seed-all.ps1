param(
    [switch]$Reset
)

$ErrorActionPreference = "Stop"
$GatewayUrl = "http://localhost:8080"
$ContainerName = "aquasentinel-mysql"
$DbName = "maintenance_db"
$DbUser = "root"

Write-Host "============================================================" -ForegroundColor Cyan
Write-Host " AQUASENTINEL - SEEDER INTERVENTIONS (CORRIGÉ)" -ForegroundColor Cyan
Write-Host "============================================================" -ForegroundColor Cyan

if (-not (Invoke-WebRequest -Uri "$GatewayUrl/actuator/health" -Method Get -UseBasicParsing -ErrorAction SilentlyContinue)) {
    Write-Error "Gateway non joignable sur $GatewayUrl"
    exit 1
}

# --- RESET LOGIQUE ---
if ($Reset) {
    Write-Host "[Reset] Suppression des données de test (IDs 101-110)..." -ForegroundColor Yellow
    $sqlReset = @"
SET FOREIGN_KEY_CHECKS = 0;
DELETE FROM status_history WHERE maintenance_request_id BETWEEN 101 AND 110;
DELETE FROM technician_assignments WHERE maintenance_request_id BETWEEN 101 AND 110;
DELETE FROM part_usages WHERE maintenance_request_id BETWEEN 101 AND 110;
DELETE FROM intervention_reports WHERE maintenance_request_id BETWEEN 101 AND 110;
DELETE FROM maintenance_requests WHERE id BETWEEN 101 AND 110;
SET FOREIGN_KEY_CHECKS = 1;
"@
    $sqlReset | docker exec -i $ContainerName mysql -u $DbUser $DbName
}

# --- SEEDING EXTERNES ---
# Dans un cas réel, ces appels seraient dynamiques. Ici, on maintient les IDs cohérents.
$techConfirmeId = 201; $techConfirmeName = "Amine TechConf"
$techAbsentId = 204; $techAbsentName = "Mehdi TechAbs"
$bHopitalId = 301
$bEcoleId = 302
$bImmeubleId = 303
$partZeroRef = "P-ZERO"
$leakVerifiedId = "V-401"
$leakNewId = "N-402"

Write-Host "ID Utiles récupérés : TechC=$techConfirmeId, TechA=$techAbsentId, BuildingH=$bHopitalId, LeakV=$leakVerifiedId, PartZero=$partZeroRef"

# --- REMPLACEMENT ET INJECTION ---
$sqlTemplate = Get-Content "seed-interventions.sql" -Raw
$finalSql = $sqlTemplate `
    .Replace("{{TECH_CONFIRME_ID}}", "$techConfirmeId") `
    .Replace("{{TECH_CONFIRME_NAME}}", "$techConfirmeName") `
    .Replace("{{TECH_ABSENT_ID}}", "$techAbsentId") `
    .Replace("{{TECH_ABSENT_NAME}}", "$techAbsentName") `
    .Replace("{{BUILDING_HOPITAL}}", "$bHopitalId") `
    .Replace("{{BUILDING_ECOLE}}", "$bEcoleId") `
    .Replace("{{BUILDING_IMMEUBLE}}", "$bImmeubleId") `
    .Replace("{{PART_STOCK0_REF}}", "$partZeroRef") `
    .Replace("{{LEAK_VERIFIED_ID}}", "$leakVerifiedId") `
    .Replace("{{LEAK_NEW_ID}}", "$leakNewId")

$finalSql | docker exec -i $ContainerName mysql -u $DbUser $DbName
Write-Host "Injection terminée." -ForegroundColor Green
