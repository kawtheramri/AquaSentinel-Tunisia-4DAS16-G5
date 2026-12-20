package com.aquasentinel.servicepiecesrechange.dto;

import java.time.LocalDateTime;

public record SmartReserveResponse(
        Long reservationId,
        Long maintenanceRequestId,
        String partReference,
        int quantity,
        String reservationStatus,
        String maintenanceStatus,
        String maintenancePriority,
        LocalDateTime expiresAt,
        String decision,
        String reason
) {}
