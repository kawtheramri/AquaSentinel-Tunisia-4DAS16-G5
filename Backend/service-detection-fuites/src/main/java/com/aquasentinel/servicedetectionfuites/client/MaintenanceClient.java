package com.aquasentinel.servicedetectionfuites.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.List;

@FeignClient(name = "service-interventions")
public interface MaintenanceClient {

    @GetMapping("/api/maintenance-requests")
    List<Request> findAll();

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Request(Long id, Long buildingId, String leakDetectionId,
                   String status, String priority, String partReference) {}
}
