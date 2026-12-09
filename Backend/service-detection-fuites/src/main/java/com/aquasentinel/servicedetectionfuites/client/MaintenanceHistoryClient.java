package com.aquasentinel.servicedetectionfuites.client;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;

@FeignClient(name = "service-interventions", contextId = "maintenanceHistoryClient")
public interface MaintenanceHistoryClient {

    @GetMapping("/api/maintenance-requests")
    JsonNode findAll();
}
