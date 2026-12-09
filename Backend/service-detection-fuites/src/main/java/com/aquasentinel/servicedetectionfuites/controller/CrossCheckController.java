package com.aquasentinel.servicedetectionfuites.controller;

import com.aquasentinel.servicedetectionfuites.service.CrossCheckService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/leaks")
@RequiredArgsConstructor
public class CrossCheckController {

    private final CrossCheckService service;

    @GetMapping("/{id}/cross-check")
    public ResponseEntity<CrossCheckService.Result> crossCheck(@PathVariable String id) {
        CrossCheckService.Result result = service.check(id);
        int code = "WATER_INDISPONIBLE".equals(result.verdict()) ? 503 : 200;
        return ResponseEntity.status(code).body(result);
    }
}
