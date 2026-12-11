package com.aquasentinel.serviceconsommation.messaging;

import java.time.LocalDateTime;

// A1 : meme format que celui attendu par Leak Detection (Events.MeasurementRecordedEvent)
// periodHours : duree couverte par la consommation (depuis le releve precedent)
public record MeasurementRecordedEvent(String eventId, String measurementId, Long buildingId, String meterRef,
                                       LocalDateTime measuredAt, Double consumptionM3, Double periodHours) {
}
