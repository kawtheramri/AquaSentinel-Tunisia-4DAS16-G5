package com.aquasentinel.servicefacturation.dto;

import java.math.BigDecimal;
import java.util.List;

public record TariffProposalDTO(
        Long buildingId, String category, int occupants, Long tariffPlanId,
        int days, double recommendedQuotaM3, List<Scenario> scenarios) {

    public record Scenario(String label, double consumptionM3, BigDecimal surcharge, BigDecimal total) {}
}
