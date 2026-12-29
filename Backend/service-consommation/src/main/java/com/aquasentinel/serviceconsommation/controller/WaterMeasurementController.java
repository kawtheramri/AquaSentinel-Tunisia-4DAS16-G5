package com.aquasentinel.serviceconsommation.controller;

import com.aquasentinel.serviceconsommation.dto.CorrectionRequest;
import com.aquasentinel.serviceconsommation.dto.MeasurementRequest;
import com.aquasentinel.serviceconsommation.entity.MeasurementCorrection;
import com.aquasentinel.serviceconsommation.entity.WaterMeasurement;
import com.aquasentinel.serviceconsommation.service.SilentMeterService;
import com.aquasentinel.serviceconsommation.service.WaterMeasurementService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@Tag(name = "Releves")
@RestController
@RequestMapping("/api/measurements")
@RequiredArgsConstructor
public class WaterMeasurementController {

    private final WaterMeasurementService service;
    private final SilentMeterService silentMeterService;

    @Operation(summary = "Liste des releves (filtre par batiment possible)")
    @ApiResponse(responseCode = "200", description = "Liste des releves")
    @GetMapping
    public List<WaterMeasurement> getAll(@RequestParam(required = false) Long buildingId) {
        return buildingId == null ? service.findAll() : service.findByBuilding(buildingId);
    }

    @Operation(summary = "Releve par id")
    @ApiResponse(responseCode = "200", description = "Releve trouve")
    @ApiResponse(responseCode = "404", description = "Releve introuvable")
    @GetMapping("/{id}")
    public WaterMeasurement getById(@PathVariable Long id) {
        return service.findById(id);
    }

    @Operation(summary = "Dernier index valide d'un compteur (utilise par Building pour cloturer un compteur)")
    @ApiResponse(responseCode = "200", description = "Dernier index trouve")
    @ApiResponse(responseCode = "404", description = "Aucun releve pour ce compteur")
    @GetMapping("/meters/{meterRef}/last")
    public Map<String, Object> lastIndex(@PathVariable String meterRef) {
        return service.lastIndex(meterRef);
    }

    // M2
    @Operation(summary = "Compteurs actifs sans releve depuis N jours (appelle Building et Maintenance)")
    @ApiResponse(responseCode = "200", description = "Liste des compteurs silencieux")
    @ApiResponse(responseCode = "400", description = "days doit etre superieur ou egal a 1")
    @ApiResponse(responseCode = "503", description = "Building indisponible")
    @GetMapping("/silent-meters")
    public SilentMeterService.Result silentMeters(@RequestParam(defaultValue = "7") int days) {
        return silentMeterService.findSilentMeters(days);
    }

    @Operation(summary = "Enregistrer un releve (verifie dans Building, publie measurement.recorded)")
    @ApiResponse(responseCode = "201", description = "Releve enregistre (VALID, ou INVALID si l'index baisse)")
    @ApiResponse(responseCode = "400", description = "Champ obligatoire manquant ou valeur invalide")
    @ApiResponse(responseCode = "404", description = "Batiment introuvable")
    @ApiResponse(responseCode = "409", description = "Doublon, releve anterieur ou batiment non actif")
    @ApiResponse(responseCode = "422", description = "Compteur non actif / pas de ce batiment, date incoherente")
    @ApiResponse(responseCode = "503", description = "Building indisponible")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public WaterMeasurement create(@Valid @RequestBody MeasurementRequest request) {
        return service.create(request.toEntity());
    }

    @Operation(summary = "Modifier un releve")
    @ApiResponse(responseCode = "200", description = "Releve modifie")
    @ApiResponse(responseCode = "400", description = "Donnees invalides ou index incoherent")
    @ApiResponse(responseCode = "404", description = "Releve introuvable")
    @ApiResponse(responseCode = "409", description = "Doublon")
    @PutMapping("/{id}")
    public WaterMeasurement update(@PathVariable Long id, @Valid @RequestBody MeasurementRequest request) {
        return service.update(id, request.toEntity());
    }

    @Operation(summary = "Supprimer un releve")
    @ApiResponse(responseCode = "204", description = "Releve supprime")
    @ApiResponse(responseCode = "404", description = "Releve introuvable")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }

    // ----- corrections d'un relevé -----
    @Operation(summary = "Corriger un releve")
    @ApiResponse(responseCode = "201", description = "Correction enregistree")
    @ApiResponse(responseCode = "400", description = "Donnees invalides ou index incoherent")
    @ApiResponse(responseCode = "404", description = "Releve introuvable")
    @PostMapping("/{id}/corrections")
    @ResponseStatus(HttpStatus.CREATED)
    public MeasurementCorrection addCorrection(@PathVariable Long id, @Valid @RequestBody CorrectionRequest request) {
        return service.addCorrection(id, request.toEntity());
    }

    @Operation(summary = "Historique des corrections d'un releve")
    @ApiResponse(responseCode = "200", description = "Corrections")
    @ApiResponse(responseCode = "404", description = "Releve introuvable")
    @GetMapping("/{id}/corrections")
    public List<MeasurementCorrection> getCorrections(@PathVariable Long id) {
        return service.getCorrections(id);
    }
}
