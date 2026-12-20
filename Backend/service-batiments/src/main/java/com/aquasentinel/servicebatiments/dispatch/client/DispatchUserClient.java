package com.aquasentinel.servicebatiments.dispatch.client;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;

@FeignClient(name = "service-utilisateurs", contextId = "dispatchUserClient")
public interface DispatchUserClient {

    @GetMapping("/api/users")
    JsonNode getAllUsers();
}