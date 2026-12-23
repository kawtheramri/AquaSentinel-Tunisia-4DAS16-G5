package com.aquasentinel.servicefacturation.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ConsumptionSummaryDTO(
        Long buildingId,
        LocalDate periodStart,
        LocalDate periodEnd,
        int readingsCount,
        int excludedCount,
        BigDecimal totalConsumptionM3,
        BigDecimal dailyAverageM3
) {}
