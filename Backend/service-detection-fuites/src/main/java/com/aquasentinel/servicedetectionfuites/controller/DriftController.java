package com.aquasentinel.servicedetectionfuites.controller;

import com.aquasentinel.servicedetectionfuites.exception.ApiError;
import com.aquasentinel.servicedetectionfuites.service.DriftService;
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
public class DriftController {

    private final DriftService service;

    @Operation(summary = "Détecter une dérive de consommation",
            description = "Compare les N derniers jours aux N jours précédents. Verdict : STABLE, DERIVE_SUSPECTE ou DONNEES_INSUFFISANTES.")
    @ApiResponse(responseCode = "200", description = "Verdict calculé")
    @ApiResponse(responseCode = "400", description = "buildingId manquant, ou paramètre qui n'est pas un nombre",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "503", description = "Service Consommation indisponible (verdict WATER_INDISPONIBLE)")
    @GetMapping("/drift")
    public ResponseEntity<DriftService.Result> drift(@Parameter(description = "Identifiant du bâtiment", example = "1") @RequestParam Long buildingId,
                                                     @Parameter(description = "Nombre de jours par période (minimum 1)") @RequestParam(defaultValue = "7") int days) {
        DriftService.Result r = service.analyze(buildingId, Math.max(1, days));
        int code = "WATER_INDISPONIBLE".equals(r.verdict()) ? 503 : 200;
        return ResponseEntity.status(code).body(r);
    }
}
