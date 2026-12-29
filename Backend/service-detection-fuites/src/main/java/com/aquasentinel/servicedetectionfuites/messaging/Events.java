package com.aquasentinel.servicedetectionfuites.messaging;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.LocalDateTime;
import java.util.UUID;

public final class Events {

    private Events() {}

    /** Reçu de Water Consumption. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record MeasurementRecordedEvent(String eventId, String measurementId, Long buildingId,
                                           LocalDateTime measuredAt, Double consumptionM3,
                                           Double periodHours) {}

    /** Reçu de Maintenance. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record InterventionCompletedEvent(String eventId, Long interventionId, Long buildingId,
                                             String leakDetectionId, LocalDateTime completedAt) {}

    /** Publié par A1. */
    public record LeakDetectedEvent(String eventId, String eventType, String leakId, Long buildingId,
                                    String rule, String suspectedType, String riskLevel,
                                    Double measuredDailyM3, Double expectedDailyM3,
                                    Double estimatedLossM3Day, LocalDateTime detectedAt,
                                    LocalDateTime occurredAt) {}

    /** Publié par A2 : tout ce dont Maintenance a besoin pour créer l'intervention. */
    public record LeakConfirmedEvent(String eventId, String eventType, String leakId, Long buildingId,
                                     String riskLevel, String priority, LocalDateTime slaDeadline,
                                     Double estimatedLossM3Day, Double estimatedDailyCostTnd,
                                     String probableCause, String reason, LocalDateTime occurredAt) {}

    /** Publié par A2 pour service-interventions : mêmes champs que sa classe event.LeakAlertConfirmed. */
    public record LeakAlertConfirmedEvent(UUID eventId, String leakDetectionId, Long buildingId,
                                          String severity, Double estimatedLossM3Day) {}

    /** Publié par A3 : pour que Billing calcule les économies. */
    public record LeakResolvedEvent(String eventId, String eventType, String leakId, Long buildingId,
                                    Long interventionId, Double leakDurationDays,
                                    Double waterSavedM3PerMonth, Double savingTndPerMonth,
                                    LocalDateTime occurredAt) {}
}
