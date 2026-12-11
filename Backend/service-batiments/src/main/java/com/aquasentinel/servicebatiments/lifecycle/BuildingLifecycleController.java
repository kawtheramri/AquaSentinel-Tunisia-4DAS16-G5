package com.aquasentinel.servicebatiments.lifecycle;

import entity.Building;
import entity.MeterReplacement;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Controller
public class BuildingLifecycleController {

    private final BuildingLifecycleService service;

    public BuildingLifecycleController(BuildingLifecycleService service) {
        this.service = service;
    }

    @QueryMapping
    public List<MeterReplacement> meterReplacements(@Argument Long buildingId) {
        return service.replacements(buildingId);
    }

    @MutationMapping
    public MeterReplacement replaceMeterWithReading(@Argument Long buildingId,
                                                    @Argument Long oldMeterId,
                                                    @Argument Map<String, Object> newMeter) {
        String meterRef = (String) newMeter.get("meterRef");
        Double initialIndexM3 = ((Number) newMeter.get("initialIndexM3")).doubleValue();
        LocalDate installedAt = newMeter.get("installedAt") != null
                ? LocalDate.parse(newMeter.get("installedAt").toString())
                : null;
        return service.replaceMeterWithReading(buildingId, oldMeterId, meterRef, initialIndexM3, installedAt);
    }

    @MutationMapping
    public Building deactivateBuildingSafely(@Argument Long id) {
        return service.deactivateBuildingSafely(id);
    }

    @MutationMapping
    public boolean deleteBuilding(@Argument Long id) {
        return service.deleteBuilding(id);
    }
}
