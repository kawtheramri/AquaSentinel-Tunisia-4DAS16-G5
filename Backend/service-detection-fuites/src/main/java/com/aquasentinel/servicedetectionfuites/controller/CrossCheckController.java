package com.aquasentinel.servicedetectionfuites.controller;

import com.aquasentinel.servicedetectionfuites.exception.ApiError;
import com.aquasentinel.servicedetectionfuites.service.CrossCheckService;
import io.swagger.v3.oas.annotations.Operation;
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
public class CrossCheckController {

    private final CrossCheckService service;

    @Operation(summary = "Contre-vérifier une fuite avec les derniers relevés",
            description = "Verdict : FUITE_PERSISTANTE, FAUSSE_ALERTE_PROBABLE ou DONNEES_INSUFFISANTES.")
    @ApiResponse(responseCode = "200", description = "Verdict calculé")
    @ApiResponse(responseCode = "404", description = "Fuite introuvable",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "409", description = "La fuite n'est plus ouverte (ni NEW ni VERIFIED)",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "503", description = "Service Consommation indisponible (verdict WATER_INDISPONIBLE)")
    @GetMapping("/{id}/cross-check")
    public ResponseEntity<CrossCheckService.Result> crossCheck(@PathVariable String id) {
        CrossCheckService.Result result = service.check(id);
        int code = "WATER_INDISPONIBLE".equals(result.verdict()) ? 503 : 200;
        return ResponseEntity.status(code).body(result);
    }
}
