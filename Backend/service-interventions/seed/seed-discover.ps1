$ErrorActionPreference = 'Stop'
$GatewayUrl = "http://localhost:8080"

function Get-Resource($path) {
    try {
        return Invoke-RestMethod -Uri "$GatewayUrl$path" -Method Get -UseBasicParsing
    } catch {
        Write-Host "Erreur lors de l'appel $path : $($_.Exception.Message)" -ForegroundColor Red
    }
}

Write-Host "--- Découverte des données existantes ---"

Write-Host "1. Techniciens ACTIVE"
Get-Resource "/api/users?role=TECHNICIAN" | Where-Object { $_.status -eq 'ACTIVE' } | Format-Table id, name, level, speciality, activeAssignmentsCount

Write-Host "2. Bâtiments (GraphQL)"
$gqlQuery = @{ query = "{ buildings { id name type status } }" } | ConvertTo-Json
try {
    Invoke-RestMethod -Uri "$GatewayUrl/graphql" -Method Post -Body $gqlQuery -ContentType "application/json" | Select-Object -ExpandProperty data | Select-Object -ExpandProperty buildings | Format-Table
} catch {
    Write-Host "Erreur GraphQL : $($_.Exception.Message)" -ForegroundColor Red
}

Write-Host "3. Pièces"
Get-Resource "/api/parts" | Format-Table reference, name, quantity

Write-Host "4. Fuites"
Get-Resource "/api/leaks" | Format-Table id, buildingId, status
