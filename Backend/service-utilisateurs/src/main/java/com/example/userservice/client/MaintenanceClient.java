package com.example.userservice.client;

import com.example.userservice.dto.Remote;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.List;

/** Maintenance Service (service-interventions), résolu via Eureka. */
@FeignClient(name = "service-interventions", contextId = "userMaintenanceClient")
public interface MaintenanceClient {

    @GetMapping("/api/maintenance-requests")
    List<Remote.MaintenanceRequest> findAll();

    @GetMapping("/api/maintenance-requests/{id}")
    Remote.MaintenanceRequest findById(@PathVariable("id") Long id);
}
