
package com.aquasentinel.servicefacturation.controller;

import com.aquasentinel.servicefacturation.dto.BuildingVerificationDTO;
import com.aquasentinel.servicefacturation.service.BuildingVerificationService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/billing/buildings")
public class BuildingVerificationController {

    private final BuildingVerificationService service;

    public BuildingVerificationController(
            BuildingVerificationService service) {
        this.service = service;
    }

    @GetMapping("/{buildingId}/verify")
    public BuildingVerificationDTO verifyBuilding(
            @PathVariable Long buildingId) {

        return service.verifyBuilding(buildingId);
    }
}
