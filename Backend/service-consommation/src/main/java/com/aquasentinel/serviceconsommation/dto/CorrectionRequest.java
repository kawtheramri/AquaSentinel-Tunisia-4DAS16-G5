package com.aquasentinel.serviceconsommation.dto;

import com.aquasentinel.serviceconsommation.entity.MeasurementCorrection;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;

public record CorrectionRequest(
        @Schema(example = "128") @NotNull @PositiveOrZero BigDecimal newIndexM3,
        @Schema(example = "Erreur de lecture") @NotBlank String reason,
        @Schema(example = "3") Long correctedBy) {

    public MeasurementCorrection toEntity() {
        return MeasurementCorrection.builder()
                .newIndexM3(newIndexM3)
                .reason(reason)
                .correctedBy(correctedBy)
                .build();
    }
}
