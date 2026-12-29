package com.example.userservice.controller;

import com.example.userservice.dto.Insights;
import com.example.userservice.exception.GlobalExceptionHandler.ErrorBody;
import com.example.userservice.service.TechnicianInsightService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.*;

/** Fonctionnalités synchrones inter-services (toutes sous /api/users pour passer par la route Gateway). */
@RestController
@RequestMapping("/api/users")
@Tag(name = "Inter-services", description = "Fonctions métier qui appellent Maintenance, Leak Detection et Building (OpenFeign via Eureka)")
public class TechnicianInsightController {

    private final TechnicianInsightService service;

    public TechnicianInsightController(TechnicianInsightService service) { this.service = service; }

    @Operation(summary = "S1 – Charge de travail d'un technicien",
            description = "Appelle Maintenance. Interventions actives pondérées par priorité (CRITICAL 5, HIGH 3, MEDIUM 2, LOW 1), "
                    + "retards, niveau FREE / NORMAL / HIGH / OVERLOADED et recommandation.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Charge calculée"),
            @ApiResponse(responseCode = "400", description = "L'utilisateur n'a pas le rôle TECHNICIAN", content = @Content(schema = @Schema(implementation = ErrorBody.class))),
            @ApiResponse(responseCode = "404", description = "Utilisateur introuvable", content = @Content(schema = @Schema(implementation = ErrorBody.class))),
            @ApiResponse(responseCode = "503", description = "Service Maintenance indisponible", content = @Content(schema = @Schema(implementation = ErrorBody.class)))
    })
    @GetMapping("/{id}/workload")
    public Insights.Workload workload(@PathVariable Long id) { return service.workload(id); }

    @Operation(summary = "S2 – Désactivation sécurisée",
            description = "Appelle Maintenance. Refusée si le technicien a une intervention IN_PROGRESS ; sinon désactive le compte "
                    + "et publie user.deactivated et user.technician.unavailable (réaffectation des interventions planifiées).")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Compte désactivé, nombre d'interventions à réaffecter"),
            @ApiResponse(responseCode = "404", description = "Utilisateur introuvable", content = @Content(schema = @Schema(implementation = ErrorBody.class))),
            @ApiResponse(responseCode = "409", description = "Intervention en cours ou compte déjà inactif", content = @Content(schema = @Schema(implementation = ErrorBody.class))),
            @ApiResponse(responseCode = "503", description = "Service Maintenance indisponible : la désactivation n'est pas faite", content = @Content(schema = @Schema(implementation = ErrorBody.class)))
    })
    @PatchMapping("/{id}/deactivate-safely")
    public Insights.SafeDeactivation deactivateSafely(@PathVariable Long id) { return service.deactivateSafely(id); }

    @Operation(summary = "S3 – Meilleurs techniciens pour un bâtiment",
            description = "Appelle Building (GraphQL), Leak Detection et Maintenance. Classement selon la zone, la disponibilité, "
                    + "la charge, la spécialité et la gravité des fuites. Répond en mode dégradé si Leak ou Maintenance est arrêté.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Top 3 des techniciens et urgence"),
            @ApiResponse(responseCode = "404", description = "Bâtiment introuvable", content = @Content(schema = @Schema(implementation = ErrorBody.class))),
            @ApiResponse(responseCode = "409", description = "Bâtiment inactif", content = @Content(schema = @Schema(implementation = ErrorBody.class))),
            @ApiResponse(responseCode = "503", description = "Service Bâtiments indisponible", content = @Content(schema = @Schema(implementation = ErrorBody.class)))
    })
    @GetMapping("/technicians/recommendation")
    public Insights.Recommendation recommend(@Parameter(description = "Identifiant du bâtiment", example = "1") @RequestParam Long buildingId,
                                             @Parameter(description = "Spécialité souhaitée", example = "Plomberie") @RequestParam(required = false) String speciality) {
        return service.recommend(buildingId, speciality);
    }

    @Operation(summary = "S4 – Rapport de performance d'un technicien",
            description = "Appelle Maintenance, Leak Detection et Building. Interventions terminées, temps moyen, coût, "
                    + "m³ d'eau économisés, fuites critiques réparées, bâtiments servis et badge.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Rapport calculé (degradedServices liste les services injoignables)"),
            @ApiResponse(responseCode = "400", description = "L'utilisateur n'a pas le rôle TECHNICIAN", content = @Content(schema = @Schema(implementation = ErrorBody.class))),
            @ApiResponse(responseCode = "404", description = "Utilisateur introuvable", content = @Content(schema = @Schema(implementation = ErrorBody.class))),
            @ApiResponse(responseCode = "503", description = "Service Maintenance indisponible", content = @Content(schema = @Schema(implementation = ErrorBody.class)))
    })
    @GetMapping("/{id}/performance-report")
    public Insights.PerformanceReport performance(@PathVariable Long id) { return service.performanceReport(id); }
}
