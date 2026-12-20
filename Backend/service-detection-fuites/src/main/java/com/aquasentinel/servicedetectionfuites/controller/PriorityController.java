package com.aquasentinel.servicedetectionfuites.controller;

import com.aquasentinel.servicedetectionfuites.service.PriorityService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/leaks")
@RequiredArgsConstructor
public class PriorityController {

    private final PriorityService service;

    @GetMapping("/priorities")
    public ResponseEntity<PriorityService.Result> priorities(
            @RequestParam(required = false) String city,
            @RequestParam(required = false) String type) {
        PriorityService.Result r = service.rank(city, type);
        int code = switch (r.status()) {
            case "BUILDING_INDISPONIBLE" -> 503;
            case "SCHEMA_INCOMPATIBLE" -> 502;
            default -> 200;
        };
        return ResponseEntity.status(code).body(r);
    }
}
