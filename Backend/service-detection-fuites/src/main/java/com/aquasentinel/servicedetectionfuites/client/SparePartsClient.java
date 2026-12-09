package com.aquasentinel.servicedetectionfuites.client;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;

@FeignClient(name = "service-pieces-rechange", contextId = "sparePartsClient")
public interface SparePartsClient {

    @GetMapping("/api/parts")
    JsonNode findAll();
}
