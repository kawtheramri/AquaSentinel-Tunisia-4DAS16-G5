package com.aquasentinel.servicepiecesrechange.messaging;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.LocalDateTime;

@JsonIgnoreProperties(ignoreUnknown = true)
public record LeakDetectedEvent(
        String eventId,
        String leakId,
        Long buildingId,
        String riskLevel,
        String suspectedType,
        Double estimatedLossM3Day,
        LocalDateTime detectedAt
) {}
