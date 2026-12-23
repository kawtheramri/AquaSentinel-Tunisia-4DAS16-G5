package com.aquasentinel.serviceconsommation.messaging;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.LocalDateTime;

// A3 : publie par Leak Detection quand une reparation est validee
@JsonIgnoreProperties(ignoreUnknown = true)
public record LeakResolvedEvent(String eventId, String leakId, Long buildingId, Double leakDurationDays,
                                Double waterSavedM3PerMonth, LocalDateTime occurredAt) {
}
