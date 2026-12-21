package com.example.userservice.client;

import com.example.userservice.dto.Remote;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/** Leak Detection Service (service-detection-fuites), résolu via Eureka. */
@FeignClient(name = "service-detection-fuites", contextId = "userLeakClient")
public interface LeakClient {

    @GetMapping("/api/leaks")
    List<Remote.Leak> findByBuilding(@RequestParam("buildingId") Long buildingId);

    @GetMapping("/api/leaks/{id}")
    Remote.Leak findById(@PathVariable("id") String id);
}
