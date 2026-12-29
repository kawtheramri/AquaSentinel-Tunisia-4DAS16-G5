package com.aquasentinel.servicedetectionfuites.controller;

import com.aquasentinel.servicedetectionfuites.service.PriorityService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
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
public class PriorityController {

    private final PriorityService service;

    @Operation(summary = "Classer les bâtiments par priorité",
            description = "Les bâtiments qui perdent le plus d'eau par rapport à leur consommation estimée sont en premier.")
    @ApiResponse(responseCode = "200", description = "Classement calculé")
    @ApiResponse(responseCode = "502", description = "Réponse GraphQL inattendue de Bâtiments (SCHEMA_INCOMPATIBLE)")
    @ApiResponse(responseCode = "503", description = "Service Bâtiments indisponible (BUILDING_INDISPONIBLE)")
    @GetMapping("/priorities")
    public ResponseEntity<PriorityService.Result> priorities(
            @Parameter(description = "Ville") @RequestParam(required = false) String city,
            @Parameter(description = "Type de bâtiment (HOUSE, HOTEL, OFFICE...)") @RequestParam(required = false) String type) {
        PriorityService.Result r = service.rank(city, type);
        int code = switch (r.status()) {
            case "BUILDING_INDISPONIBLE" -> 503;
            case "SCHEMA_INCOMPATIBLE" -> 502;
            default -> 200;
        };
        return ResponseEntity.status(code).body(r);
    }
}
