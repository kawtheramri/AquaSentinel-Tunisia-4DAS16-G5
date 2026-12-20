package com.aquasentinel.servicepiecesrechange.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record RestockPlanResponse(
        int horizonDays,
        int activeInterventions,
        int activeCriticalLeaks,
        BigDecimal totalEstimatedCost,
        List<Item> items
) {
    public record Item(
            Long partId,
            String reference,
            String name,
            String supplierName,
            Integer leadTimeDays,
            int quantityInStock,
            int reservedQuantity,
            int availableQuantity,
            int projectedDemand,
            int projectedDeficit,
            int suggestedOrderQty,
            BigDecimal estimatedCost,
            String priority,
            LocalDate orderByDate,
            String reason
    ) {}
}
