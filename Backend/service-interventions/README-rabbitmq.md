# Événements RabbitMQ – service-interventions

Dans RabbitMQ Management (`http://localhost:15672`), utilisez l'exchange `aquasentinel.events` et le champ **Routing key** indiqué. Les files consommatrices sont `interventions.leak-alert-confirmed` et `interventions.part-restocked`; elles sont durables et rejettent les messages après 4 livraisons (première livraison + 3 retries) vers leur DLQ.

## Publier `LeakAlertConfirmed`

Routing key: `leak.alert.confirmed`

```json
{
  "eventId": "723cb39b-faca-43ae-a86f-5e6b987034d1",
  "leakDetectionId": "LEAK-42",
  "buildingId": 12,
  "severity": "HIGH",
  "estimatedLossM3Day": 8.5
}
```

L'alerte `LEAK-42` doit déjà exister avec le statut `VERIFIED`; le bâtiment `12` doit être actif.

## Publier `PartRestocked`

Routing key: `part.restocked`

```json
{
  "eventId": "9bd7d30a-9060-427a-aab2-e8de0bdc61bc",
  "partReference": "PIPE-20",
  "availableQuantity": 12
}
```

## Publier `TechnicianUnavailable`

Routing key: `user.technician.unavailable`

```json
{
  "eventId": "4aaf50f5-925e-4c39-92ae-b8716b584031",
  "technicianId": 27,
  "reason": "LEAVE",
  "unavailableFrom": "2026-12-15",
  "unavailableUntil": "2026-12-22"
}
```

`unavailableUntil` peut être `null`; dans ce cas, toutes les interventions planifiées à partir de `unavailableFrom` sont traitées.

## Événements émis par ce service

- `intervention.completed`: `eventId`, `maintenanceRequestId`, `leakDetectionId`, `buildingId`, `result`, `parts` (objets `reference` et `quantity`), `completedAt`.
- `intervention.ready`: `eventId`, `maintenanceRequestId`, `technicianIds`, `scheduledDate`.
- `intervention.reassigned`: `eventId`, `maintenanceRequestId`, `fromTechnicianId`, `toTechnicianId`, `priority`, `scheduledDate`, `outcome`, `escalated`.

Les champs `eventId` des exemples doivent être UUID différents si vous republiez le message pour rejouer un cas. Republier le même UUID vérifie l'idempotence et ne relance pas le traitement.
