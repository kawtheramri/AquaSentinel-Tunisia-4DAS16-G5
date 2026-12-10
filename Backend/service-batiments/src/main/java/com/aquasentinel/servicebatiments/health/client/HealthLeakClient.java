package com.aquasentinel.servicebatiments.health.client;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;

@FeignClient(name = "service-detection-fuites", contextId = "healthLeakClient")
public interface HealthLeakClient {

    @GetMapping("/api/leaks")
    JsonNode leaks();
}
