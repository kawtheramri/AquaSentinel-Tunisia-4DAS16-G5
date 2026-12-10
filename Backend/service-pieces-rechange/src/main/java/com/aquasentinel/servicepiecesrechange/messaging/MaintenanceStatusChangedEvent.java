package com.aquasentinel.servicepiecesrechange.messaging;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.LocalDateTime;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record MaintenanceStatusChangedEvent(
        String eventId,
        Long maintenanceRequestId,
        String oldStatus,
        String newStatus,
        LocalDateTime changedAt,
        List<PartUsage> partsUsed
) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PartUsage(String partReference, Integer quantity) {}
}
