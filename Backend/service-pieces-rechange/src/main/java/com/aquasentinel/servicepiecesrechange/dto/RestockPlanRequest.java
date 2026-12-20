package com.aquasentinel.servicepiecesrechange.dto;

import java.math.BigDecimal;
import java.util.List;

public record RestockPlanRequest(
        Integer horizonDays
) {
    public int horizonOrDefault() { return horizonDays == null || horizonDays <= 0 ? 14 : horizonDays; }
}
