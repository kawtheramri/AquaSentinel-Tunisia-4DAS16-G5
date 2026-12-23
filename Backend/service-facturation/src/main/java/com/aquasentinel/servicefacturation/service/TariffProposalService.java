package com.aquasentinel.servicefacturation.service;

import com.aquasentinel.servicefacturation.dto.BuildingVerificationDTO;
import com.aquasentinel.servicefacturation.dto.TariffProposalDTO;
import com.aquasentinel.servicefacturation.entity.TariffPlan;
import com.aquasentinel.servicefacturation.entity.WaterInvoice;
import com.aquasentinel.servicefacturation.enums.TariffCategory;
import com.aquasentinel.servicefacturation.exception.ResourceNotFoundException;
import com.aquasentinel.servicefacturation.repository.TariffPlanRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/** S2 : plan, quota recommandé et simulation selon le profil du bâtiment (Bâtiments). */
@Service
public class TariffProposalService {

    private final BuildingVerificationService buildingService;
    private final TariffPlanRepository plans;
    private final TariffCalculator calculator;

    public TariffProposalService(BuildingVerificationService buildingService,
                                 TariffPlanRepository plans,
                                 TariffCalculator calculator) {
        this.buildingService = buildingService;
        this.plans = plans;
        this.calculator = calculator;
    }

    @Transactional(readOnly = true)
    public TariffProposalDTO propose(Long buildingId, int days) {
        if (days < 1 || days > 366) {
            throw new IllegalArgumentException("La durée doit être entre 1 et 366 jours");
        }
        BuildingVerificationDTO check = buildingService.verifyBuilding(buildingId);
        if (!check.exists()) {
            throw new ResourceNotFoundException("Bâtiment introuvable : " + buildingId);
        }
        var building = check.building();
        if (!check.active() || building.occupantsCount() == null || building.occupantsCount() <= 0
                || building.tariffCategory() == null) {
            throw new IllegalArgumentException("Bâtiment inactif ou profil incomplet");
        }
        TariffCategory category = TariffCategory.valueOf(building.tariffCategory().trim().toUpperCase());
        TariffPlan plan = plans
                .findFirstByCategoryAndActiveTrueAndValidFromLessThanEqualOrderByValidFromDesc(category, LocalDate.now())
                .orElseThrow(() -> new ResourceNotFoundException("Aucun plan actif pour " + category));
        double quota = QuotaPolicy.quota(category, building.occupantsCount(), days);

        return new TariffProposalDTO(buildingId, category.name(), building.occupantsCount(),
                plan.getId(), days, quota, List.of(
                scenario("Sobre (80 % du quota)", plan, quota * 0.8, quota),
                scenario("Au quota", plan, quota, quota),
                scenario("Excès (120 % du quota)", plan, quota * 1.2, quota)));
    }

    private TariffProposalDTO.Scenario scenario(String label, TariffPlan plan, double volume, double quota) {
        WaterInvoice simulation = new WaterInvoice();
        double rounded = Math.round(volume * 100) / 100.0;
        calculator.apply(simulation, plan, rounded, quota);
        return new TariffProposalDTO.Scenario(label, rounded,
                simulation.getSurchargeAmount(), simulation.getTotalAmount());
    }
}
