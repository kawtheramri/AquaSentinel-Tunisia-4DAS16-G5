package com.aquasentinel.servicedetectionfuites.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.List;
import java.util.Map;

@FeignClient(name = "service-batiments")
public interface BuildingClient {

    @PostMapping(value = "/graphql", consumes = MediaType.APPLICATION_JSON_VALUE)
    GraphQlResponse query(@RequestBody Map<String, String> body);

    @JsonIgnoreProperties(ignoreUnknown = true)
    record GraphQlResponse(Data data, List<Map<String, Object>> errors) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Data(List<BuildingDto> buildings) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record BuildingDto(String id, String name, String type, String status,
                       String city, Integer occupantsCount) {}
}
