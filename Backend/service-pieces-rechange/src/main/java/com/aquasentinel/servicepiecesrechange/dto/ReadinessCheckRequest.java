package com.aquasentinel.servicepiecesrechange.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public record ReadinessCheckRequest(
        @NotNull @Valid List<Item> items,
        boolean reserveIfAvailable
) {
    public record Item(
            @NotBlank String partReference,
            @Min(1) int quantity
    ) {}
}
