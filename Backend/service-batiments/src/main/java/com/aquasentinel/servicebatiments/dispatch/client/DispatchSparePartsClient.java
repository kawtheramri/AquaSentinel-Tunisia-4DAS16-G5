package com.aquasentinel.servicebatiments.dispatch.client;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;

@FeignClient(name = "service-pieces-rechange", contextId = "dispatchSparePartsClient")
public interface DispatchSparePartsClient {

    @GetMapping("/api/parts")
    JsonNode getAllParts();
}