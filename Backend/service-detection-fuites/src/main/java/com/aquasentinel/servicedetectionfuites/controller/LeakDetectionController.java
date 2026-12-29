package com.aquasentinel.servicedetectionfuites.controller;

import com.aquasentinel.servicedetectionfuites.exception.ApiError;
import com.aquasentinel.servicedetectionfuites.model.LeakDetection;
import com.aquasentinel.servicedetectionfuites.model.LeakStatusHistory;
import com.aquasentinel.servicedetectionfuites.model.LeakVerification;
import com.aquasentinel.servicedetectionfuites.service.LeakDetectionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@Tag(name = "Fuites", description = "Détection, vérification et confirmation des fuites")
@ApiResponse(responseCode = "401", description = "Jeton JWT absent, expiré ou invalide", content = @Content)
@RestController
@RequestMapping("/api/leaks")
@RequiredArgsConstructor
public class LeakDetectionController {

    private final LeakDetectionService service;

    @Operation(summary = "Lister les fuites (filtre par bâtiment possible)")
    @ApiResponse(responseCode = "200", description = "Liste des fuites")
    @ApiResponse(responseCode = "400", description = "buildingId n'est pas un nombre",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    @GetMapping
    public List<LeakDetection> getAll(@Parameter(description = "Identifiant du bâtiment (facultatif)") @RequestParam(required = false) Long buildingId) {
        return buildingId == null ? service.findAll() : service.findByBuilding(buildingId);
    }

    @Operation(summary = "Consulter une fuite")
    @ApiResponse(responseCode = "200", description = "Fuite trouvée")
    @ApiResponse(responseCode = "404", description = "Fuite introuvable",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    @GetMapping("/{id}")
    public LeakDetection getById(@PathVariable String id) {
        return service.findById(id);
    }

    @Operation(summary = "Créer une fuite",
            description = "Le service calcule la perte, le niveau de risque, la date et le statut NEW. "
                    + "Sans measurementId, il génère un identifiant : MANUEL- suivi d'un UUID.")
    @ApiResponse(responseCode = "201", description = "Fuite créée")
    @ApiResponse(responseCode = "400", description = "method, measuredValue ou expectedValue manquant, method inconnue ou JSON invalide",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "409", description = "Ce relevé (measurementId) a déjà été analysé",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public LeakDetection create(@RequestBody LeakDetection leak) {
        return service.create(leak);
    }

    @Operation(summary = "Modifier une fuite",
            description = "Recalcule la perte et le risque, et remet le statut à NEW. measurementId n'est pas modifié.")
    @ApiResponse(responseCode = "200", description = "Fuite modifiée")
    @ApiResponse(responseCode = "400", description = "method, measuredValue ou expectedValue manquant, method inconnue ou JSON invalide",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "404", description = "Fuite introuvable",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "409", description = "Une fuite résolue ne peut plus être modifiée",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    @PutMapping("/{id}")
    public LeakDetection update(@PathVariable String id, @RequestBody LeakDetection leak) {
        return service.update(id, leak);
    }

    @Operation(summary = "Supprimer une fuite (ADMIN)",
            description = "Supprime aussi ses vérifications et son historique.")
    @ApiResponse(responseCode = "204", description = "Fuite supprimée")
    @ApiResponse(responseCode = "403", description = "Rôle ADMIN obligatoire", content = @Content)
    @ApiResponse(responseCode = "404", description = "Fuite introuvable",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id) {
        service.delete(id);
    }

    // ----- actions métier -----
    @Operation(summary = "Vérifier une fuite (NEW vers VERIFIED)")
    @io.swagger.v3.oas.annotations.parameters.RequestBody(
            description = "verifiedBy : identifiant de l'utilisateur (facultatif) ; comment : commentaire (facultatif)",
            content = @Content(mediaType = "application/json",
                    examples = @ExampleObject(value = "{\"verifiedBy\": \"1\", \"comment\": \"Vérifié sur place\"}")))
    @ApiResponse(responseCode = "200", description = "Fuite vérifiée")
    @ApiResponse(responseCode = "400", description = "verifiedBy n'est pas un nombre ou JSON invalide",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "404", description = "Fuite introuvable",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "409", description = "Seule une fuite NEW peut être vérifiée",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    @PatchMapping("/{id}/verify")
    public LeakDetection verify(@PathVariable String id, @RequestBody Map<String, String> body) {
        Long verifiedById = body.get("verifiedBy") != null ? Long.valueOf(body.get("verifiedBy")) : null;
        return service.verify(id, verifiedById, body.get("comment"));
    }

    @Operation(summary = "Classer une fuite en fausse alerte")
    @io.swagger.v3.oas.annotations.parameters.RequestBody(
            description = "verifiedBy : identifiant de l'utilisateur (facultatif) ; comment : commentaire (facultatif)",
            content = @Content(mediaType = "application/json",
                    examples = @ExampleObject(value = "{\"verifiedBy\": \"1\", \"comment\": \"Vérifié sur place\"}")))
    @ApiResponse(responseCode = "200", description = "Fuite classée FALSE_POSITIVE")
    @ApiResponse(responseCode = "400", description = "verifiedBy n'est pas un nombre ou JSON invalide",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "404", description = "Fuite introuvable",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "409", description = "Une fuite résolue ne peut pas être une fausse alerte",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    @PatchMapping("/{id}/false-positive")
    public LeakDetection falsePositive(@PathVariable String id, @RequestBody Map<String, String> body) {
        Long verifiedById = body.get("verifiedBy") != null ? Long.valueOf(body.get("verifiedBy")) : null;
        return service.markFalsePositive(id, verifiedById, body.get("comment"));
    }

    @Operation(summary = "Lister les vérifications d'une fuite")
    @ApiResponse(responseCode = "200", description = "Liste des vérifications")
    @ApiResponse(responseCode = "404", description = "Fuite introuvable",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    @GetMapping("/{id}/verifications")
    public List<LeakVerification> verifications(@PathVariable String id) {
        return service.verifications(id);
    }

    @Operation(summary = "Historique des statuts d'une fuite")
    @ApiResponse(responseCode = "200", description = "Changements de statut, du plus ancien au plus récent")
    @ApiResponse(responseCode = "404", description = "Fuite introuvable",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    @GetMapping("/{id}/history")
    public List<LeakStatusHistory> history(@PathVariable String id) {
        return service.history(id);
    }
}
