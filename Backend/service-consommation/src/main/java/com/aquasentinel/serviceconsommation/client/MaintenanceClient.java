package com.aquasentinel.serviceconsommation.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.List;

@FeignClient(name = "service-interventions")
public interface MaintenanceClient {

    @GetMapping("/api/maintenance-requests")
    List<RequestDto> findAll();

    @JsonIgnoreProperties(ignoreUnknown = true)
    record RequestDto(Long id, Long buildingId, String status) {}
}
