
package com.aquasentinel.servicefacturation.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@JsonIgnoreProperties(ignoreUnknown = true)
public record MeasurementDTO(
        Long id,
        Long buildingId,
        String meterRef,
        BigDecimal indexM3,
        BigDecimal consumptionM3,
        LocalDateTime measuredAt,
        String source,
        String status
) {}
