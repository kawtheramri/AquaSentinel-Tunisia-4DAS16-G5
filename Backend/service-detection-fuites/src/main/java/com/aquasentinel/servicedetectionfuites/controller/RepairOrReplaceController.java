package com.aquasentinel.servicedetectionfuites.controller;

import com.aquasentinel.servicedetectionfuites.exception.ApiError;
import com.aquasentinel.servicedetectionfuites.service.RepairOrReplaceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Analyses", description = "Aide à la décision à partir des fuites et des autres microservices")
@ApiResponse(responseCode = "401", description = "Jeton JWT absent, expiré ou invalide", content = @Content)
@RestController
@RequestMapping("/api/leaks")
@RequiredArgsConstructor
public class RepairOrReplaceController {

    private final RepairOrReplaceService service;

    @Operation(summary = "Réparer ou remplacer ?",
            description = "Compare le coût des fuites sur 12 mois au coût d'un remplacement. Si un service est indisponible, des valeurs par défaut sont utilisées (voir sources et assumptions).")
    @ApiResponse(responseCode = "200", description = "Décision calculée")
    @ApiResponse(responseCode = "400", description = "Un paramètre n'est pas un nombre",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    @GetMapping("/buildings/{buildingId}/repair-or-replace")
    public ResponseEntity<RepairOrReplaceService.Result> repairOrReplace(
            @Parameter(description = "Identifiant du bâtiment", example = "1") @PathVariable Long buildingId,
            @Parameter(description = "Prix du m³ en TND (sinon celui de Facturation)") @RequestParam(required = false) Double waterPriceTnd,
            @Parameter(description = "Coût du remplacement en TND (sinon celui des Pièces)") @RequestParam(required = false) Double replacementCostTnd) {
        return ResponseEntity.ok(service.analyze(buildingId, waterPriceTnd, replacementCostTnd));
    }
}
