package com.aquasentinel.servicedetectionfuites.controller;

import com.aquasentinel.servicedetectionfuites.service.DiagnosticService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/leaks")
@RequiredArgsConstructor
public class DiagnosticController {

    private final DiagnosticService service;

    @GetMapping("/diagnostic/{buildingId}")
    public ResponseEntity<DiagnosticService.Result> diagnostic(@PathVariable Long buildingId) {
        DiagnosticService.Result r = service.diagnose(buildingId);
        boolean allDown = r.sources().values().stream().allMatch("INDISPONIBLE"::equals);
        return ResponseEntity.status(allDown ? 503 : 200).body(r);
    }
}
