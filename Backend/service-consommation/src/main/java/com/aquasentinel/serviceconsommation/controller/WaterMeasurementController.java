package com.aquasentinel.serviceconsommation.controller;

import com.aquasentinel.serviceconsommation.entity.MeasurementCorrection;
import com.aquasentinel.serviceconsommation.entity.WaterMeasurement;
import com.aquasentinel.serviceconsommation.service.WaterMeasurementService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "Releves")
@RestController
@RequestMapping("/api/measurements")
@RequiredArgsConstructor
public class WaterMeasurementController {

    private final WaterMeasurementService service;

    @Operation(summary = "Liste des releves (filtre par batiment possible)")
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

    @Operation(summary = "Ajouter un releve")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public WaterMeasurement create(@Valid @RequestBody WaterMeasurement measurement) {
        return service.create(measurement);
    }

    @Operation(summary = "Modifier un releve")
    @PutMapping("/{id}")
    public WaterMeasurement update(@PathVariable Long id, @Valid @RequestBody WaterMeasurement measurement) {
        return service.update(id, measurement);
    }

    @Operation(summary = "Supprimer un releve")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }

    // ----- corrections d'un relevé -----
    @Operation(summary = "Corriger un releve")
    @PostMapping("/{id}/corrections")
    @ResponseStatus(HttpStatus.CREATED)
    public MeasurementCorrection addCorrection(@PathVariable Long id, @Valid @RequestBody MeasurementCorrection correction) {
        return service.addCorrection(id, correction);
    }

    @Operation(summary = "Historique des corrections d'un releve")
    @GetMapping("/{id}/corrections")
    public List<MeasurementCorrection> getCorrections(@PathVariable Long id) {
        return service.getCorrections(id);
    }
}
