package com.aquasentinel.servicebatiments.lifecycle.client;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;

@FeignClient(name = "service-interventions", contextId = "lifecycleMaintenanceClient")
public interface LifecycleMaintenanceClient {

    @GetMapping("/api/maintenance-requests")
    JsonNode requests();
}
