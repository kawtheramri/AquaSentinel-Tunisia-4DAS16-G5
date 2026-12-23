package com.aquasentinel.servicefacturation.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.LocalDateTime;

@JsonIgnoreProperties(ignoreUnknown = true)
public record MaintenanceRequestDTO(
        Long id,
        Long buildingId,
        String leakDetectionId,
        String status,
        LocalDateTime completedAt,
        Double estimatedLossM3Day
) {}
