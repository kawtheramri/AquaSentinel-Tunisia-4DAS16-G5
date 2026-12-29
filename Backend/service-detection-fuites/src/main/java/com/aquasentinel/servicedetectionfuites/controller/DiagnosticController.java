package com.aquasentinel.servicedetectionfuites.controller;

import com.aquasentinel.servicedetectionfuites.exception.ApiError;
import com.aquasentinel.servicedetectionfuites.service.DiagnosticService;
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
public class DiagnosticController {

    private final DiagnosticService service;

    @Operation(summary = "Diagnostic complet d'un bâtiment",
            description = "Croise Consommation, Bâtiments, Interventions et les fuites ouvertes. Le champ sources indique les services indisponibles.")
    @ApiResponse(responseCode = "200", description = "Diagnostic calculé, même si une partie des services est indisponible")
    @ApiResponse(responseCode = "400", description = "buildingId n'est pas un nombre",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "503", description = "Consommation, Bâtiments et Interventions sont tous indisponibles")
    @GetMapping("/diagnostic/{buildingId}")
    public ResponseEntity<DiagnosticService.Result> diagnostic(@Parameter(description = "Identifiant du bâtiment", example = "1") @PathVariable Long buildingId) {
        DiagnosticService.Result r = service.diagnose(buildingId);
        boolean allDown = r.sources().values().stream().allMatch("INDISPONIBLE"::equals);
        return ResponseEntity.status(allDown ? 503 : 200).body(r);
    }
}
