package com.aquasentinel.servicefacturation.controller;

import com.aquasentinel.servicefacturation.dto.ConsumptionSummaryDTO;
import com.aquasentinel.servicefacturation.service.ConsumptionService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;

@RestController
@RequestMapping("/api/billing/consumption")
public class ConsumptionController {

    private final ConsumptionService service;

    public ConsumptionController(ConsumptionService service) {
        this.service = service;
    }

    @GetMapping("/{buildingId}")
    public ConsumptionSummaryDTO summarize(
            @PathVariable("buildingId") Long buildingId,
            @RequestParam("start") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam("end") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end) {
        return service.summarize(buildingId, start, end);
    }
}
