package com.aquasentinel.servicebatiments.messaging;

import java.time.LocalDateTime;

// publie sur aquasentinel.events avec la cle building.updated
// change : METER_REPLACED, STATUS_CHANGED, MANAGER_REMOVED, DELETED
public record BuildingUpdatedEvent(String eventId, String eventType, String change, Long buildingId,
                                   String code, String status, String activeMeterRef,
                                   String oldMeterRef, Double finalIndexM3, LocalDateTime occurredAt) {
}
