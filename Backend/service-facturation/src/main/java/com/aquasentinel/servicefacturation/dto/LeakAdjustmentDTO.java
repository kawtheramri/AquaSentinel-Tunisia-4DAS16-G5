package com.aquasentinel.servicefacturation.dto;

import java.math.BigDecimal;

public record LeakAdjustmentDTO(
        Long invoiceId,
        Long maintenanceRequestId,
        long leakDays,
        double measuredM3,
        double quotaM3,
        double removedM3,
        double billedM3,
        BigDecimal previousTotal,
        BigDecimal newTotal,
        BigDecimal savedAmount
) {}
