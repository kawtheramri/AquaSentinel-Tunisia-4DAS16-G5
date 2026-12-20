package com.aquasentinel.servicepiecesrechange.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record ReadinessCheckResponse(
        Long maintenanceRequestId,
        Long buildingId,
        String buildingName,
        boolean buildingCritical,
        String maintenanceStatus,
        String maintenancePriority,
        boolean technicianAvailable,
        boolean ready,
        int readinessScore,
        BigDecimal estimatedPartsCost,
        LocalDateTime estimatedDispatchAt,
        List<Line> lines,
        List<String> blockingReasons
) {
    public record Line(
            String partReference,
            String partName,
            int requestedQuantity,
            int availableQuantity,
            boolean reservedNow,
            Long reservationId,
            String status,
            String substituteReference,
            Integer leadTimeDays,
            String storageLocation,
            BigDecimal lineCost
    ) {}
}
