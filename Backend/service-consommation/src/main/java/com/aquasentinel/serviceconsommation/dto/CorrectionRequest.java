package com.aquasentinel.serviceconsommation.dto;

import com.aquasentinel.serviceconsommation.entity.MeasurementCorrection;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;

public record CorrectionRequest(
        @NotNull @PositiveOrZero BigDecimal newIndexM3,
        @NotBlank String reason,
        Long correctedBy) {

    public MeasurementCorrection toEntity() {
        return MeasurementCorrection.builder()
                .newIndexM3(newIndexM3)
                .reason(reason)
                .correctedBy(correctedBy)
                .build();
    }
}
