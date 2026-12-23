package com.aquasentinel.servicefacturation.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import java.util.List;

@FeignClient(name = "service-consommation")
public interface ConsumptionClient {

    @GetMapping("/api/measurements")
    List<MeasurementDTO> getByBuilding(@RequestParam("buildingId") Long buildingId);
}
