package com.aquasentinel.serviceconsommation.dto;

import com.aquasentinel.serviceconsommation.entity.MeasureSource;
import com.aquasentinel.serviceconsommation.entity.WaterMeasurement;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;
import java.time.LocalDateTime;

// ce que le client envoie : le statut et la consommation sont calcules par le service
public record MeasurementRequest(
        @Schema(example = "1") @NotNull Long buildingId,
        @Schema(example = "CPT-001") @NotBlank String meterRef,
        @Schema(example = "125.5") @NotNull @PositiveOrZero BigDecimal indexM3,
        @Schema(example = "2026-12-20T08:00:00") @NotNull LocalDateTime measuredAt,
        @Schema(example = "MANUAL") @NotNull MeasureSource source,
        @Schema(example = "3") Long recordedBy) {

    public WaterMeasurement toEntity() {
        return WaterMeasurement.builder()
                .buildingId(buildingId)
                .meterRef(meterRef)
                .indexM3(indexM3)
                .measuredAt(measuredAt)
                .source(source)
                .recordedBy(recordedBy)
                .build();
    }
}
