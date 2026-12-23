package com.aquasentinel.servicefacturation.controller;

import com.aquasentinel.servicefacturation.entity.QuotaAlert;
import com.aquasentinel.servicefacturation.repository.QuotaAlertRepository;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/billing/quota-alerts")
public class QuotaAlertController {

    private final QuotaAlertRepository repository;

    public QuotaAlertController(QuotaAlertRepository repository) {
        this.repository = repository;
    }

    @GetMapping
    public List<QuotaAlert> byBuilding(@RequestParam("buildingId") Long buildingId) {
        return repository.findByBuildingIdOrderByCreatedAtDesc(buildingId);
    }
}
