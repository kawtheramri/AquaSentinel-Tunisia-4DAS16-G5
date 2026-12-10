package com.aquasentinel.servicepiecesrechange.integration.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record MaintenanceRequestDto(
        Long id,
        Long buildingId,
        String leakDetectionId,
        String priority,
        String status,
        LocalDate scheduledDate,
        LocalDateTime completedAt,
        Double estimatedLossM3Day,
        BigDecimal laborCost,
        BigDecimal partsCost,
        List<AssignmentDto> assignments
) {
    public record AssignmentDto(Long id, Long technicianId, LocalDateTime assignedAt) {}

    public boolean isActiveForReservation() {
        return "OPEN".equalsIgnoreCase(status)
                || "ASSIGNED".equalsIgnoreCase(status)
                || "IN_PROGRESS".equalsIgnoreCase(status);
    }
    public boolean isClosedLike() {
        return "COMPLETED".equalsIgnoreCase(status)
                || "CLOSED".equalsIgnoreCase(status)
                || "CANCELLED".equalsIgnoreCase(status);
    }
}
