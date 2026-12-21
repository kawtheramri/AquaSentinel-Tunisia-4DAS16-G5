package com.example.userservice.controller;

import com.example.userservice.dto.Insights;
import com.example.userservice.service.TechnicianInsightService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.*;

/** Fonctionnalités synchrones inter-services (toutes sous /api/users pour passer par la route Gateway). */
@RestController
@RequestMapping("/api/users")
@Tag(name = "Inter-services", description = "Fonctions métier qui appellent Maintenance, Leak Detection et Building")
public class TechnicianInsightController {

    private final TechnicianInsightService service;

    public TechnicianInsightController(TechnicianInsightService service) { this.service = service; }

    @Operation(summary = "S1 – Charge de travail d'un technicien (appel Maintenance)")
    @GetMapping("/{id}/workload")
    public Insights.Workload workload(@PathVariable Long id) { return service.workload(id); }

    @Operation(summary = "S2 – Désactivation sécurisée : refusée si le technicien a une intervention en cours (appel Maintenance)")
    @PatchMapping("/{id}/deactivate-safely")
    public Insights.SafeDeactivation deactivateSafely(@PathVariable Long id) { return service.deactivateSafely(id); }

    @Operation(summary = "S3 – Meilleurs techniciens pour un bâtiment (appels Building, Leak Detection, Maintenance)")
    @GetMapping("/technicians/recommendation")
    public Insights.Recommendation recommend(@RequestParam Long buildingId,
                                             @RequestParam(required = false) String speciality) {
        return service.recommend(buildingId, speciality);
    }

    @Operation(summary = "S4 – Rapport de performance d'un technicien (appels Maintenance, Leak Detection, Building)")
    @GetMapping("/{id}/performance-report")
    public Insights.PerformanceReport performance(@PathVariable Long id) { return service.performanceReport(id); }
}
