package com.aquasentinel.servicepiecesrechange.controller;

import com.aquasentinel.servicepiecesrechange.dto.*;
import com.aquasentinel.servicepiecesrechange.service.SparePartsOrchestrationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/parts/orchestration")
@RequiredArgsConstructor
@Tag(name = "Spare Parts Orchestration", description = "Fonctions metier avancees: sync inter-services et pilotage intelligent du stock")
public class SparePartsOrchestrationController {

    private final SparePartsOrchestrationService service;

    @Operation(summary = "S1 - Reservation intelligente (sync: service-interventions)",
            description = "Verifie le statut/priorite de l'intervention puis applique une politique de reservation (TTL, seuil de securite, idempotence).")
    @PostMapping("/reservations/smart-reserve")
    @ResponseStatus(HttpStatus.CREATED)
    public SmartReserveResponse smartReserve(@Valid @RequestBody SmartReserveRequest request) {
        return service.smartReserve(request);
    }

    @Operation(summary = "S2 - Recommandation de kit de reparation (sync: service-detection-fuites)",
            description = "Analyse la fuite detectee et propose un kit de pieces (substitution, cout, disponibilite, reservation optionnelle).")
    @PostMapping("/repair-kits/recommend")
    public RepairKitResponse recommendRepairKit(@Valid @RequestBody RepairKitRequest request) {
        return service.recommendRepairKit(request);
    }

    @Operation(summary = "M1 - Readiness check intervention (sync: interventions + batiments + utilisateurs)",
            description = "Verifie la preparation terrain: intervention, criticite batiment, technicien disponible, stock/substituts, reservation atomique.")
    @PostMapping("/interventions/{maintenanceRequestId}/readiness-check")
    public ReadinessCheckResponse readinessCheck(@PathVariable Long maintenanceRequestId,
                                                 @Valid @RequestBody ReadinessCheckRequest request) {
        return service.readinessCheck(maintenanceRequestId, request);
    }

    @Operation(summary = "M2 - Plan de reapprovisionnement predictif (sync: interventions + fuites + batiments)",
            description = "Calcule la demande projetee selon interventions actives et fuites critiques, puis propose un plan de commande priorise.")
    @PostMapping("/restock-plan/generate")
    public RestockPlanResponse generateRestockPlan(@RequestBody(required = false) RestockPlanRequest request) {
        return service.generateRestockPlan(request == null ? new RestockPlanRequest(14) : request);
    }
}
