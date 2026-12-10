package com.aquasentinel.servicebatiments.health.client;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(name = "service-consommation", contextId = "healthWaterClient")
public interface HealthWaterClient {

    @GetMapping("/api/measurements")
    JsonNode measurements(@RequestParam("buildingId") Long buildingId);
}
