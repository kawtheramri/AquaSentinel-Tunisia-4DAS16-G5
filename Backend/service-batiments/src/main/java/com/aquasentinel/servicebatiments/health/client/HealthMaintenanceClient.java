package com.aquasentinel.servicebatiments.health.client;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;

@FeignClient(name = "service-interventions", contextId = "healthMaintenanceClient")
public interface HealthMaintenanceClient {

    @GetMapping("/api/maintenance-requests")
    JsonNode requests();
}
