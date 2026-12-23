package com.aquasentinel.servicefacturation.dto;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

public record GenerateInvoiceRequest(
        @NotNull Long buildingId,
        @NotNull LocalDate periodStart,
        @NotNull LocalDate periodEnd
) {}
