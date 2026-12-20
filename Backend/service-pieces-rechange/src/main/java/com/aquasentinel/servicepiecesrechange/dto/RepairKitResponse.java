package com.aquasentinel.servicepiecesrechange.dto;

import java.math.BigDecimal;
import java.util.List;

public record RepairKitResponse(
        String leakDetectionId,
        String riskLevel,
        Long buildingId,
        boolean canFulfillNow,
        double fulfillmentRate,
        BigDecimal estimatedKitCost,
        List<RepairKitItem> items
) {
    public record RepairKitItem(
            String requestedCategory,
            String recommendedPartReference,
            String recommendedPartName,
            int recommendedQuantity,
            int availableQuantity,
            boolean available,
            String substituteFor,
            String supplierName,
            Integer leadTimeDays,
            BigDecimal lineCost,
            String note
    ) {}
}
