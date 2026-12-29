package com.aquasentinel.serviceconsommation.dto;

import com.aquasentinel.serviceconsommation.entity.MeasureSource;
import com.aquasentinel.serviceconsommation.entity.WaterMeasurement;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;
import java.time.LocalDateTime;

// ce que le client envoie : le statut et la consommation sont calcules par le service
public record MeasurementRequest(
        @NotNull Long buildingId,
        @NotBlank String meterRef,
        @NotNull @PositiveOrZero BigDecimal indexM3,
        @NotNull LocalDateTime measuredAt,
        @NotNull MeasureSource source,
        Long recordedBy) {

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
