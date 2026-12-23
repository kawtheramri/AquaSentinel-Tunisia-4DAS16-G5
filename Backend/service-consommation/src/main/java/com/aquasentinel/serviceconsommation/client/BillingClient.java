package com.aquasentinel.serviceconsommation.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@FeignClient(name = "service-facturation")
public interface BillingClient {

    @GetMapping("/api/tariff-plans")
    List<TariffPlanDto> findTariffPlans();

    @JsonIgnoreProperties(ignoreUnknown = true)
    record TariffPlanDto(Long id, String category, BigDecimal fixedFee, BigDecimal taxRate,
                         LocalDate validFrom, Boolean active, List<TierDto> tiers) {}

    // toM3 est null pour la derniere tranche
    @JsonIgnoreProperties(ignoreUnknown = true)
    record TierDto(Integer tierOrder, BigDecimal toM3, BigDecimal pricePerM3) {}
}
