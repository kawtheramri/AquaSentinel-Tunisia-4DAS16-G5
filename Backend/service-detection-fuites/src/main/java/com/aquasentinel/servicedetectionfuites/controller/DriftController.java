package com.aquasentinel.servicedetectionfuites.controller;

import com.aquasentinel.servicedetectionfuites.service.DriftService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/leaks")
@RequiredArgsConstructor
public class DriftController {

    private final DriftService service;

    @GetMapping("/drift")
    public ResponseEntity<DriftService.Result> drift(@RequestParam Long buildingId,
                                                     @RequestParam(defaultValue = "7") int days) {
        DriftService.Result r = service.analyze(buildingId, Math.max(1, days));
        int code = "WATER_INDISPONIBLE".equals(r.verdict()) ? 503 : 200;
        return ResponseEntity.status(code).body(r);
    }
}
