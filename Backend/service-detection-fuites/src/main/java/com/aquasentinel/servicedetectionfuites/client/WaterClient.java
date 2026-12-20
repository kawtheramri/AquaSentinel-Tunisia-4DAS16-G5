package com.aquasentinel.servicedetectionfuites.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@FeignClient(name = "service-consommation")
public interface WaterClient {

    @GetMapping("/api/measurements")
    List<Measurement> findByBuilding(@RequestParam("buildingId") Long buildingId);

    record Measurement(Long id, BigDecimal consumptionM3,
                       LocalDateTime measuredAt, String status) {}
}
