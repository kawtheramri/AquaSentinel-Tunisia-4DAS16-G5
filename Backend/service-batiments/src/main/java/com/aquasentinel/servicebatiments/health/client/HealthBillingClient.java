package com.aquasentinel.servicebatiments.health.client;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(name = "service-facturation", contextId = "healthBillingClient")
public interface HealthBillingClient {

    @GetMapping("/api/invoices")
    JsonNode invoices(@RequestParam("buildingId") Long buildingId);
}
