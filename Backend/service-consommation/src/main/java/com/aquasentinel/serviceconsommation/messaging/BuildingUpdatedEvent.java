package com.aquasentinel.serviceconsommation.messaging;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.LocalDateTime;

// A2 : publie par Building. change : METER_REPLACED, STATUS_CHANGED, MANAGER_REMOVED, DELETED
@JsonIgnoreProperties(ignoreUnknown = true)
public record BuildingUpdatedEvent(String eventId, String change, Long buildingId, String status,
                                   LocalDateTime occurredAt) {
}
