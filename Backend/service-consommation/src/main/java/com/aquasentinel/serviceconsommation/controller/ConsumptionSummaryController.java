package com.aquasentinel.serviceconsommation.controller;

import com.aquasentinel.serviceconsommation.entity.ConsumptionSummary;
import com.aquasentinel.serviceconsommation.entity.PeriodType;
import com.aquasentinel.serviceconsommation.service.BillEstimateService;
import com.aquasentinel.serviceconsommation.service.ConsumptionSummaryService;
import com.aquasentinel.serviceconsommation.service.LeakShareService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@Tag(name = "Bilans")
@RestController
@RequestMapping("/api/summaries")
@RequiredArgsConstructor
public class ConsumptionSummaryController {

    private final ConsumptionSummaryService service;
    private final LeakShareService leakShareService;
    private final BillEstimateService billEstimateService;

    @Operation(summary = "Liste des bilans (filtre par batiment possible)")
    @ApiResponse(responseCode = "200", description = "Liste des bilans")
    @GetMapping
    public List<ConsumptionSummary> getAll(@RequestParam(required = false) Long buildingId) {
        return buildingId == null ? service.findAll() : service.findByBuilding(buildingId);
    }

    @Operation(summary = "Bilan par id")
    @ApiResponse(responseCode = "200", description = "Bilan trouve")
    @ApiResponse(responseCode = "404", description = "Bilan introuvable")
    @GetMapping("/{id}")
    public ConsumptionSummary getById(@PathVariable Long id) {
        return service.findById(id);
    }

    // ex : POST /api/summaries/compute?buildingId=1&periodType=MONTH&periodStart=2026-11-01
    @Operation(summary = "Calculer le bilan d'un batiment sur une periode")
    @ApiResponse(responseCode = "200", description = "Bilan calcule")
    @ApiResponse(responseCode = "400", description = "Parametre invalide")
    @PostMapping("/compute")
    public ConsumptionSummary compute(@RequestParam Long buildingId,
                                      @RequestParam PeriodType periodType,
                                      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate periodStart) {
        return service.compute(buildingId, periodType, periodStart);
    }

    // S2
    @Operation(summary = "Part des fuites dans un bilan (appelle Leak Detection)")
    @ApiResponse(responseCode = "200", description = "Volume perdu et consommation nette")
    @ApiResponse(responseCode = "404", description = "Bilan introuvable")
    @ApiResponse(responseCode = "503", description = "Leak Detection indisponible")
    @GetMapping("/{id}/leak-share")
    public LeakShareService.Result leakShare(@PathVariable Long id) {
        return leakShareService.leakShare(id);
    }

    // M1, ex : GET /api/summaries/bill-estimate?buildingId=1&month=2026-12-01
    @Operation(summary = "Estimer la facture du mois (appelle Building et Billing)")
    @ApiResponse(responseCode = "200", description = "Facture estimee")
    @ApiResponse(responseCode = "400", description = "Parametre manquant ou date invalide")
    @ApiResponse(responseCode = "404", description = "Batiment introuvable")
    @ApiResponse(responseCode = "422", description = "Aucun releve ou aucun plan tarifaire actif")
    @ApiResponse(responseCode = "503", description = "Building ou Billing indisponible")
    @GetMapping("/bill-estimate")
    public BillEstimateService.Result billEstimate(@RequestParam Long buildingId,
                                                   @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate month) {
        return billEstimateService.estimate(buildingId, month);
    }

    @Operation(summary = "Supprimer un bilan")
    @ApiResponse(responseCode = "204", description = "Bilan supprime")
    @ApiResponse(responseCode = "404", description = "Bilan introuvable")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }
}
