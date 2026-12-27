param([switch]$Reset)

$ErrorActionPreference = 'Stop'
$Gateway   = 'http://localhost:8080'
$Container = 'aquasentinel-mysql'
$Db        = 'maintenance_db'
$SqlFile   = Join-Path $PSScriptRoot 'seed-interventions.sql'
$Inv       = [System.Globalization.CultureInfo]::InvariantCulture

function Read-Body($response) {
    return [System.Text.Encoding]::UTF8.GetString($response.RawContentStream.ToArray())
}

function Get-Json([string]$Path) {
    try {
        $r = Invoke-WebRequest -Uri ($Gateway + $Path) -UseBasicParsing
    } catch {
        throw "GET $Path a echoue : $($_.Exception.Message)"
    }
    $obj = (Read-Body $r) | ConvertFrom-Json
    return $obj
}
function Invoke-PostJson([string]$Path, [string]$Json) {
    $bytes = [System.Text.Encoding]::UTF8.GetBytes($Json)
    try {
        $r = Invoke-WebRequest -Uri ($Gateway + $Path) -Method Post -Body $bytes -ContentType 'application/json; charset=utf-8' -UseBasicParsing
    } catch {
        throw "POST $Path a echoue : $($_.Exception.Message)"
    }
    return (Read-Body $r) | ConvertFrom-Json
}

function Invoke-Sql([string]$Sql) {
    $tmp = Join-Path $env:TEMP 'seed_interventions.sql'
    [System.IO.File]::WriteAllText($tmp, $Sql, (New-Object System.Text.UTF8Encoding($false)))
    docker cp $tmp ($Container + ':/tmp/seed.sql')
    if ($LASTEXITCODE -ne 0) { throw 'docker cp a echoue' }
    docker exec $Container sh -c "mysql -u root --default-character-set=utf8mb4 $Db < /tmp/seed.sql"
    if ($LASTEXITCODE -ne 0) { throw 'Execution SQL echouee (voir le message MySQL ci-dessus)' }
    docker exec $Container rm -f /tmp/seed.sql | Out-Null
    Remove-Item $tmp -Force
}

Write-Host '=== AquaSentinel : seeder service-interventions ===' -ForegroundColor Cyan

# 1. Prerequis
$running = docker ps --format '{{.Names}}'
if ($running -notcontains $Container) {
    throw "Le conteneur $Container ne tourne pas. Lancez : docker start $Container"
}
try {
    Invoke-WebRequest -Uri ($Gateway + '/actuator/health') -UseBasicParsing | Out-Null
} catch {
    throw "La Gateway ne repond pas sur $Gateway"
}

# 2. Donnees existantes dans les autres services (lecture seule)
$users = Get-Json '/api/users?role=TECHNICIAN&status=ACTIVE&active=true&size=100'
$techs = @($users.content | Sort-Object id)
if ($techs.Count -lt 2) { throw 'Il faut au moins 2 techniciens ACTIVE dans service-utilisateurs.' }
$techA = $techs[0]
$techB = $techs[1]
$nameA = ("$($techA.firstName) $($techA.lastName)").Replace("'", "''")
$nameB = ("$($techB.firstName) $($techB.lastName)").Replace("'", "''")

$gql = Invoke-PostJson '/graphql' '{"query":"{ buildings { id name type status } }"}'
$buildings = @($gql.data.buildings | Where-Object { $_.status -eq 'ACTIVE' } | Sort-Object id)
if ($buildings.Count -lt 1) { throw 'Aucun batiment ACTIVE dans service-batiments.' }
$bIds = @($buildings | Select-Object -First 3 -ExpandProperty id)
$bHopital  = $bIds[0]
$bEcole    = $bIds[[Math]::Min(1, $bIds.Count - 1)]
$bImmeuble = $bIds[[Math]::Min(2, $bIds.Count - 1)]

$parts = @(Get-Json '/api/parts')
$partZero = $parts | Where-Object { $_.quantityInStock -eq 0 } | Select-Object -First 1
if (-not $partZero) { throw 'Aucune piece a stock 0 dans service-pieces-rechange (creez-en une via Swagger).' }
$partGood = $parts | Where-Object { $_.quantityInStock -ge 10 } | Sort-Object quantityInStock -Descending | Select-Object -First 1
if (-not $partGood) { throw 'Aucune piece avec un stock >= 10 dans service-pieces-rechange.' }

$leaks = @(Get-Json '/api/leaks')
$leakVerified = $leaks | Where-Object { $_.status -eq 'VERIFIED' } | Select-Object -First 1
$leakNew = $leaks | Where-Object { $_.status -eq 'NEW' } | Select-Object -First 1

Write-Host "Technicien A (charge)   : $($techA.id) $nameA"
Write-Host "Technicien B (absent)   : $($techB.id) $nameB"
Write-Host "Batiments utilises      : $bHopital / $bEcole / $bImmeuble"
Write-Host "Piece stock 0           : $($partZero.reference)"
Write-Host "Piece bon stock         : $($partGood.reference)"

# 3. Placeholders
$map = [ordered]@{
    '{{B_HOPITAL}}'      = [string]$bHopital
    '{{B_ECOLE}}'        = [string]$bEcole
    '{{B_IMMEUBLE}}'     = [string]$bImmeuble
    '{{T_A_ID}}'         = [string]$techA.id
    '{{T_A_NAME}}'       = $nameA
    '{{T_B_ID}}'         = [string]$techB.id
    '{{T_B_NAME}}'       = $nameB
    '{{PART_ZERO_REF}}'  = ([string]$partZero.reference).Replace("'", "''")
    '{{PART_ZERO_PRICE}}' = ([double]$partZero.unitPrice).ToString($Inv)
    '{{PART_GOOD_REF}}'  = ([string]$partGood.reference).Replace("'", "''")
    '{{PART_GOOD_PRICE}}' = ([double]$partGood.unitPrice).ToString($Inv)
}
$sql = [System.IO.File]::ReadAllText($SqlFile, [System.Text.Encoding]::UTF8)
foreach ($k in $map.Keys) { $sql = $sql.Replace($k, $map[$k]) }
if ($sql -match '\{\{') { throw 'Placeholders non remplaces dans seed-interventions.sql' }

# 4. Reset et injection
$existing = [int](docker exec $Container mysql -u root -N -e "SELECT COUNT(*) FROM maintenance_requests WHERE id BETWEEN 101 AND 110;" $Db)
if ($existing -gt 0 -and -not $Reset) {
    Write-Host "Le seed existe deja ($existing demandes 101-110). Relancez avec -Reset." -ForegroundColor Yellow
    exit 0
}
$resetSql = @"
SET FOREIGN_KEY_CHECKS = 0;
DELETE FROM status_history WHERE maintenance_request_id BETWEEN 101 AND 110;
DELETE FROM technician_assignments WHERE maintenance_request_id BETWEEN 101 AND 110;
DELETE FROM part_usages WHERE maintenance_request_id BETWEEN 101 AND 110;
DELETE FROM intervention_reports WHERE maintenance_request_id BETWEEN 101 AND 110;
DELETE FROM maintenance_requests WHERE id BETWEEN 101 AND 110;
SET FOREIGN_KEY_CHECKS = 1;

"@
if ($Reset) { $sql = $resetSql + $sql }
Invoke-Sql $sql

# 5. Resume
$summary = @(
    [pscustomobject]@{ Id = 101; Statut = 'OPEN';         Scenario = 'Affectation automatique' }
    [pscustomobject]@{ Id = 102; Statut = 'OPEN';         Scenario = 'Estimation, reservation avec bon stock' }
    [pscustomobject]@{ Id = 103; Statut = 'OPEN';         Scenario = 'Affectation priorite CRITICAL' }
    [pscustomobject]@{ Id = 104; Statut = 'ASSIGNED';     Scenario = 'Evenement technicien indisponible' }
    [pscustomobject]@{ Id = 105; Statut = 'WAITING_PART'; Scenario = 'Evenement part.restocked' }
    [pscustomobject]@{ Id = 106; Statut = 'IN_PROGRESS';  Scenario = 'Cloture SUCCESS' }
    [pscustomobject]@{ Id = 107; Statut = 'IN_PROGRESS';  Scenario = 'Cloture FAILED' }
    [pscustomobject]@{ Id = 108; Statut = 'COMPLETED';    Scenario = 'Affichage rapport, pieces, historique' }
    [pscustomobject]@{ Id = 109; Statut = 'CANCELLED';    Scenario = 'Affichage du badge' }
    [pscustomobject]@{ Id = 110; Statut = 'IN_PROGRESS';  Scenario = 'Indicateurs a reaffecter et escaladee' }
)
$summary | Format-Table -AutoSize

$ids = [ordered]@{
    technicien_charge   = @{ id = $techA.id; nom = $nameA }
    technicien_absent   = @{ id = $techB.id; nom = $nameB }
    batiments           = @($bHopital, $bEcole, $bImmeuble)
    piece_stock_zero    = @{ id = $partZero.id; reference = $partZero.reference }
    piece_bon_stock     = @{ id = $partGood.id; reference = $partGood.reference }
    fuite_verified      = $(if ($leakVerified) { $leakVerified.id } else { $null })
    fuite_new           = $(if ($leakNew) { $leakNew.id } else { $null })
}
$ids | ConvertTo-Json -Depth 4 | Set-Content (Join-Path $PSScriptRoot 'seed-ids.json') -Encoding UTF8
Write-Host 'Seed termine. Identifiants utiles enregistres dans seed-ids.json' -ForegroundColor Green