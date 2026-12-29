package com.aquasentinel.servicedetectionfuites.controller;

import com.aquasentinel.servicedetectionfuites.exception.ApiError;
import com.aquasentinel.servicedetectionfuites.exception.NotFoundException;
import com.aquasentinel.servicedetectionfuites.model.DetectionRule;
import com.aquasentinel.servicedetectionfuites.repository.DetectionRuleRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "Règles de détection", description = "Seuils utilisés pour détecter une fuite")
@ApiResponse(responseCode = "401", description = "Jeton JWT absent, expiré ou invalide", content = @Content)
@RestController
@RequestMapping("/api/rules")
@RequiredArgsConstructor
public class DetectionRuleController {

    private final DetectionRuleRepository repo;

    @Operation(summary = "Lister les règles de détection")
    @ApiResponse(responseCode = "200", description = "Liste des règles")
    @GetMapping
    public List<DetectionRule> getAll() { return repo.findAll(); }

    @Operation(summary = "Consulter une règle")
    @ApiResponse(responseCode = "200", description = "Règle trouvée")
    @ApiResponse(responseCode = "404", description = "Règle introuvable",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    @GetMapping("/{id}")
    public DetectionRule getById(@PathVariable String id) {
        return repo.findById(id).orElseThrow(() -> new NotFoundException("Règle introuvable : " + id));
    }

    @Operation(summary = "Créer une règle")
    @ApiResponse(responseCode = "201", description = "Règle créée")
    @ApiResponse(responseCode = "400", description = "JSON invalide",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DetectionRule create(@RequestBody DetectionRule rule) {
        rule.setId(null);
        return repo.save(rule);
    }

    @Operation(summary = "Modifier une règle")
    @ApiResponse(responseCode = "200", description = "Règle modifiée")
    @ApiResponse(responseCode = "400", description = "JSON invalide",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "404", description = "Règle introuvable",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    @PutMapping("/{id}")
    public DetectionRule update(@PathVariable String id, @RequestBody DetectionRule rule) {
        getById(id);
        rule.setId(id);
        return repo.save(rule);
    }

    @Operation(summary = "Supprimer une règle (ADMIN)")
    @ApiResponse(responseCode = "204", description = "Règle supprimée")
    @ApiResponse(responseCode = "403", description = "Rôle ADMIN obligatoire", content = @Content)
    @ApiResponse(responseCode = "404", description = "Règle introuvable",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id) {
        getById(id);
        repo.deleteById(id);
    }
}
