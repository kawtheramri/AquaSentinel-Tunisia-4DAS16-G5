package com.aquasentinel.servicepiecesrechange.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record SmartReserveRequest(
        @NotNull Long maintenanceRequestId,
        @NotBlank String partReference,
        @Min(1) int quantity
) {}
