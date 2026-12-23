package com.aquasentinel.serviceconsommation.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDateTime;
import java.util.List;

@FeignClient(name = "service-detection-fuites")
public interface LeakClient {

    @GetMapping("/api/leaks")
    List<LeakDto> findByBuilding(@RequestParam("buildingId") Long buildingId);

    @JsonIgnoreProperties(ignoreUnknown = true)
    record LeakDto(String id, String status, Double estimatedLossM3Day, LocalDateTime detectedAt) {}
}
