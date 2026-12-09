package com.aquasentinel.servicedetectionfuites.controller;

import com.aquasentinel.servicedetectionfuites.service.RepairOrReplaceService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/leaks")
@RequiredArgsConstructor
public class RepairOrReplaceController {

    private final RepairOrReplaceService service;

    @GetMapping("/buildings/{buildingId}/repair-or-replace")
    public ResponseEntity<RepairOrReplaceService.Result> repairOrReplace(
            @PathVariable Long buildingId,
            @RequestParam(required = false) Double waterPriceTnd,
            @RequestParam(required = false) Double replacementCostTnd) {
        return ResponseEntity.ok(service.analyze(buildingId, waterPriceTnd, replacementCostTnd));
    }
}
