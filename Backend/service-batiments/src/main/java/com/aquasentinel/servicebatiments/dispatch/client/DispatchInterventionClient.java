package com.aquasentinel.servicebatiments.dispatch.client;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;

@FeignClient(name = "service-interventions", contextId = "dispatchInterventionClient")
public interface DispatchInterventionClient {

    @GetMapping("/api/maintenance-requests")
    JsonNode getAllMaintenanceRequests();
}