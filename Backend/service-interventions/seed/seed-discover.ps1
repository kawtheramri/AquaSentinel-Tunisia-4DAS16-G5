$ErrorActionPreference = 'Stop'
$Gateway = 'http://localhost:8080'

function Get-Json([string]$Path) {
    $r = Invoke-WebRequest -Uri ($Gateway + $Path) -UseBasicParsing
    return [System.Text.Encoding]::UTF8.GetString($r.RawContentStream.ToArray()) | ConvertFrom-Json
}

Write-Host '1. Techniciens ACTIVE'
$u = Get-Json '/api/users?role=TECHNICIAN&status=ACTIVE&active=true&size=100'
$u.content | ForEach-Object { [pscustomobject]@{ id = $_.id; nom = "$($_.firstName) $($_.lastName)"; speciality = $_.technicianProfile.speciality; disponibilite = $_.technicianProfile.availability } } | Format-Table

Write-Host '2. Batiments'
$b = Invoke-WebRequest -Uri "$Gateway/graphql" -Method Post -ContentType 'application/json' -Body '{"query":"{ buildings { id name type status } }"}' -UseBasicParsing
([System.Text.Encoding]::UTF8.GetString($b.RawContentStream.ToArray()) | ConvertFrom-Json).data.buildings | Format-Table

Write-Host '3. Pieces'
@(Get-Json '/api/parts') | Format-Table reference, quantityInStock, reservedQuantity, status

Write-Host '4. Fuites'
@(Get-Json '/api/leaks') | Format-Table id, buildingId, status