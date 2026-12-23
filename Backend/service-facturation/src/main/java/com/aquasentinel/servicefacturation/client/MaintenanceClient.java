package com.aquasentinel.servicefacturation.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "service-interventions")
public interface MaintenanceClient {

    @GetMapping("/api/maintenance-requests/{id}")
    MaintenanceRequestDTO getById(@PathVariable("id") Long id);
}
