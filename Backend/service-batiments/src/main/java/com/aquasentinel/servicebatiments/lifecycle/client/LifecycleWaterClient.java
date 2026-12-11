package com.aquasentinel.servicebatiments.lifecycle.client;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(name = "service-consommation", contextId = "lifecycleWaterClient")
public interface LifecycleWaterClient {

    @GetMapping("/api/measurements")
    JsonNode measurements(@RequestParam("buildingId") Long buildingId);

    // dernier index valide d'un compteur (404 si aucun releve)
    @GetMapping("/api/measurements/meters/{meterRef}/last")
    JsonNode lastIndex(@PathVariable("meterRef") String meterRef);
}
