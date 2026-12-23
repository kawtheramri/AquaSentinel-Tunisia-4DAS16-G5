package com.aquasentinel.servicefacturation.service;

import com.aquasentinel.servicefacturation.dto.BuildingVerificationDTO;
import com.aquasentinel.servicefacturation.dto.ConsumptionSummaryDTO;
import com.aquasentinel.servicefacturation.dto.GenerateInvoiceRequest;
import com.aquasentinel.servicefacturation.entity.TariffPlan;
import com.aquasentinel.servicefacturation.entity.WaterInvoice;
import com.aquasentinel.servicefacturation.enums.InvoiceStatus;
import com.aquasentinel.servicefacturation.enums.TariffCategory;
import com.aquasentinel.servicefacturation.exception.ResourceNotFoundException;
import com.aquasentinel.servicefacturation.repository.TariffPlanRepository;
import com.aquasentinel.servicefacturation.repository.WaterInvoiceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * M1 : génération d'une facture en combinant deux microservices
 *  - Bâtiments (GraphQL) : le bâtiment existe, est actif, donne sa catégorie et ses occupants
 *  - Consommation (REST) : volume réellement consommé sur la période
 */
@Service
public class SmartInvoiceService {

    private final BuildingVerificationService buildingService;
    private final ConsumptionService consumptionService;
    private final TariffPlanRepository planRepository;
    private final WaterInvoiceRepository invoiceRepository;
    private final TariffCalculator calculator;
    private final com.aquasentinel.servicefacturation.repository.LeakHoldRepository leakHolds;

    public SmartInvoiceService(BuildingVerificationService buildingService,
                               ConsumptionService consumptionService,
                               TariffPlanRepository planRepository,
                               WaterInvoiceRepository invoiceRepository,
                               TariffCalculator calculator,
                               com.aquasentinel.servicefacturation.repository.LeakHoldRepository leakHolds) {
        this.buildingService = buildingService;
        this.consumptionService = consumptionService;
        this.planRepository = planRepository;
        this.invoiceRepository = invoiceRepository;
        this.calculator = calculator;
        this.leakHolds = leakHolds;
    }

    @Transactional
    public WaterInvoice generate(GenerateInvoiceRequest request) {
        LocalDate start = request.periodStart();
        LocalDate end = request.periodEnd();
        if (end.isBefore(start)) {
            throw new IllegalArgumentException("La date de fin doit suivre la date de début");
        }
        if (invoiceRepository.existsByBuildingIdAndPeriodStartAndPeriodEndAndStatusNot(
                request.buildingId(), start, end, InvoiceStatus.CANCELLED)) {
            throw new IllegalArgumentException("Une facture existe déjà pour ce bâtiment et cette période");
        }

        // 1) Service Bâtiments : éligibilité et profil
        BuildingVerificationDTO check = buildingService.verifyBuilding(request.buildingId());
        if (!check.exists()) {
            throw new ResourceNotFoundException("Bâtiment introuvable : " + request.buildingId());
        }
        if (!check.active()) {
            throw new IllegalArgumentException("Le bâtiment n'est pas actif : facturation impossible");
        }
        var building = check.building();
        if (building.occupantsCount() == null || building.occupantsCount() <= 0) {
            throw new IllegalArgumentException("Le nombre d'occupants du bâtiment n'est pas renseigné");
        }
        TariffCategory category = parseCategory(building.tariffCategory());

        // 2) Base locale : plan tarifaire applicable à la catégorie
        TariffPlan plan = planRepository
                .findFirstByCategoryAndActiveTrueAndValidFromLessThanEqualOrderByValidFromDesc(category, end)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Aucun plan tarifaire actif pour la catégorie " + category));

        // 3) Service Consommation : volume réel de la période
        ConsumptionSummaryDTO consumption = consumptionService.summarize(request.buildingId(), start, end);
        double total = consumption.totalConsumptionM3().doubleValue();

        // 4) Règle métier : quota = occupants x litres/jour/personne x jours
        long days = ChronoUnit.DAYS.between(start, end) + 1;
        double quota = QuotaPolicy.quota(category, building.occupantsCount(), days);

        // 5) Calcul des tranches
        WaterInvoice invoice = new WaterInvoice();
        invoice.setInvoiceNumber("INV-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        invoice.setBuildingId(request.buildingId());
        invoice.setTariffPlan(plan);
        invoice.setPeriodStart(start);
        invoice.setPeriodEnd(end);
        invoice.setConsumptionM3(total);
        invoice.setQuotaM3(quota);

        calculator.apply(invoice, plan, total, quota);
        // Fuite non résolue : la facture ne peut être que provisoire
        invoice.setStatus(leakHolds.existsByBuildingIdAndResolvedAtIsNull(request.buildingId())
                ? InvoiceStatus.PROVISIONAL : InvoiceStatus.DRAFT);

        return invoiceRepository.save(invoice);
    }

    private TariffCategory parseCategory(String value) {
        try {
            return TariffCategory.valueOf(value.trim().toUpperCase());
        } catch (Exception e) {
            throw new IllegalArgumentException(
                    "Catégorie tarifaire du bâtiment invalide ou absente : " + value);
        }
    }
}
