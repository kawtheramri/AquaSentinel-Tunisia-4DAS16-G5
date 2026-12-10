package com.aquasentinel.servicebatiments.dispatch.client;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;

@FeignClient(name = "service-detection-fuites", contextId = "dispatchLeakClient")
public interface DispatchLeakClient {

    @GetMapping("/api/leaks")
    JsonNode getAllLeaks();
}