package com.example.userservice.client;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.Map;

/** Building Service (service commun en GraphQL) : endpoint unique POST /graphql. */
@FeignClient(name = "service-batiments", contextId = "userBuildingClient")
public interface BuildingGraphqlClient {

    @PostMapping(value = "/graphql", consumes = "application/json")
    JsonNode query(@RequestBody Map<String, Object> request);
}
