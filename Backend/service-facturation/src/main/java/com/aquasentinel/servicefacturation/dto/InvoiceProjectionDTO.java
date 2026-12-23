package com.aquasentinel.servicefacturation.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record InvoiceProjectionDTO(
        Long buildingId, String month, LocalDate lastReadingDate,
        double consumedM3, double dailyAverageM3, double projectedM3,
        double quotaM3, BigDecimal projectedAmount, String risk,
        LocalDate quotaExceededOn) {}
