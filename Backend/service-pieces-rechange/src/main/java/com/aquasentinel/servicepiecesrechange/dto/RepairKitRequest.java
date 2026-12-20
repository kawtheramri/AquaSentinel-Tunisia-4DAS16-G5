package com.aquasentinel.servicepiecesrechange.dto;

import jakarta.validation.constraints.NotBlank;
import java.math.BigDecimal;

public record RepairKitRequest(
        @NotBlank String leakDetectionId,
        boolean reserve,
        Long maintenanceRequestId
) {}

