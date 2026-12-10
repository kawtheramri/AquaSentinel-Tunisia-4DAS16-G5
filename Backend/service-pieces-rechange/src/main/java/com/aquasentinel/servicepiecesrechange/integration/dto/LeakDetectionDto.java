package com.aquasentinel.servicepiecesrechange.integration.dto;

import java.time.LocalDateTime;

public record LeakDetectionDto(
        String id,
        Long buildingId,
        String measurementId,
        Long maintenanceRequestId,
        String ruleId,
        LocalDateTime detectedAt,
        Boolean isSimulated,
        String method,
        Double measuredValue,
        Double expectedValue,
        Double estimatedLossM3Day,
        String riskLevel,
        String status
) {}
