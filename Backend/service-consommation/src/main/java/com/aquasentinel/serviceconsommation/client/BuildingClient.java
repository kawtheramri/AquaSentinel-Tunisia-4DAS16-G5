package com.aquasentinel.serviceconsommation.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.List;
import java.util.Map;

// Building expose une API GraphQL : un seul appel pour le batiment et ses compteurs
@FeignClient(name = "service-batiments")
public interface BuildingClient {

    @PostMapping(value = "/graphql", consumes = MediaType.APPLICATION_JSON_VALUE)
    GraphQlResponse query(@RequestBody Map<String, String> body);

    @JsonIgnoreProperties(ignoreUnknown = true)
    record GraphQlResponse(Data data, List<Map<String, Object>> errors) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Data(BuildingDto buildingById, List<MeterDto> metersByBuilding, List<BuildingDto> buildings) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record BuildingDto(String id, String code, String status, String type, String tariffCategory) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record MeterDto(String meterRef, String status, Double initialIndexM3, String installedAt) {}
}
