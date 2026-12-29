package com.aquasentinel.serviceconsommation.service;

import com.aquasentinel.serviceconsommation.client.BillingClient;
import io.swagger.v3.oas.annotations.media.Schema;
import com.aquasentinel.serviceconsommation.client.BillingClient.TariffPlanDto;
import com.aquasentinel.serviceconsommation.client.BillingClient.TierDto;
import com.aquasentinel.serviceconsommation.client.BuildingClient;
import com.aquasentinel.serviceconsommation.client.BuildingClient.BuildingDto;
import com.aquasentinel.serviceconsommation.entity.WaterMeasurement;
import com.aquasentinel.serviceconsommation.exception.NotFoundException;
import com.aquasentinel.serviceconsommation.exception.ServiceUnavailableException;
import com.aquasentinel.serviceconsommation.exception.UnprocessableException;
import com.aquasentinel.serviceconsommation.repository.WaterMeasurementRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

// M1 : estimer la facture du mois avec Building (categorie du batiment) et Billing (plan tarifaire)
@Slf4j
@Service
@RequiredArgsConstructor
public class BillEstimateService {

    private static final Set<String> CATEGORIES = Set.of("DOMESTIC", "COMMERCIAL", "INDUSTRIAL", "HOTEL");

    private final WaterMeasurementRepository measurementRepo;
    private final BuildingClient buildingClient;
    private final BillingClient billingClient;

    @Schema(name = "FactureEstimee")
    public record Result(Long buildingId, String buildingCode, LocalDate month, String category, Long tariffPlanId,
                         BigDecimal consumedM3, int measuredDays, BigDecimal projectedM3,
                         BigDecimal waterAmount, BigDecimal fixedFee, BigDecimal taxAmount, BigDecimal totalAmount) {}

    public Result estimate(Long buildingId, LocalDate date) {
        LocalDate monthStart = date.withDayOfMonth(1);
        LocalDate monthEnd = monthStart.plusMonths(1).minusDays(1);

        BuildingDto building = findBuilding(buildingId);
        String category = category(building);
        TariffPlanDto plan = findPlan(category, monthEnd);

        BigDecimal consumed = BigDecimal.ZERO;
        int measuredDays = 0;
        for (WaterMeasurement m : measurementRepo.findByBuildingIdAndMeasuredAtBetween(
                buildingId, monthStart.atStartOfDay(), monthEnd.atTime(LocalTime.MAX))) {
            if (m.getConsumptionM3() != null) {
                consumed = consumed.add(m.getConsumptionM3());
                measuredDays = Math.max(measuredDays, m.getMeasuredAt().getDayOfMonth());
            }
        }
        if (measuredDays == 0) {
            throw new UnprocessableException("Aucun relevé exploitable en " + monthStart.getMonthValue() + "/"
                    + monthStart.getYear() + " pour le bâtiment " + building.code());
        }

        // projection jusqu'a la fin du mois : moyenne par jour x nombre de jours du mois
        BigDecimal projected = consumed.multiply(BigDecimal.valueOf(monthStart.lengthOfMonth()))
                .divide(BigDecimal.valueOf(measuredDays), 3, RoundingMode.HALF_UP);

        BigDecimal water = tiersAmount(plan, projected);
        BigDecimal fixedFee = plan.fixedFee() == null ? BigDecimal.ZERO : plan.fixedFee();
        BigDecimal taxRate = plan.taxRate() == null ? BigDecimal.ZERO : plan.taxRate();   // ex : 0.19
        BigDecimal tax = water.add(fixedFee).multiply(taxRate).setScale(3, RoundingMode.HALF_UP);
        return new Result(buildingId, building.code(), monthStart, category, plan.id(), consumed, measuredDays,
                projected, water, fixedFee, tax, water.add(fixedFee).add(tax));
    }

    private BuildingDto findBuilding(Long buildingId) {
        BuildingClient.GraphQlResponse response;
        try {
            response = buildingClient.query(Map.of("query",
                    "{ buildingById(id: " + buildingId + ") { id code status type tariffCategory } }"));
        } catch (Exception e) {
            log.warn("[M1] Building indisponible : {}", e.getMessage());
            throw new ServiceUnavailableException("Building Service indisponible. Réessayez plus tard.");
        }
        if (response == null || response.data() == null || response.data().buildingById() == null) {
            throw new NotFoundException("Bâtiment introuvable : " + buildingId);
        }
        return response.data().buildingById();
    }

    // tariffCategory est un texte libre dans Building : si Billing ne le connait pas, on utilise le type du batiment
    private String category(BuildingDto building) {
        if (building.tariffCategory() != null && CATEGORIES.contains(building.tariffCategory())) {
            return building.tariffCategory();
        }
        return switch (building.type() == null ? "" : building.type()) {
            case "HOTEL" -> "HOTEL";
            case "FACTORY" -> "INDUSTRIAL";
            case "OFFICE", "PUBLIC_BUILDING" -> "COMMERCIAL";
            default -> "DOMESTIC";
        };
    }

    // plan actif le plus recent de la categorie
    private TariffPlanDto findPlan(String category, LocalDate monthEnd) {
        List<TariffPlanDto> plans;
        try {
            plans = billingClient.findTariffPlans();
        } catch (Exception e) {
            log.warn("[M1] Billing indisponible : {}", e.getMessage());
            throw new ServiceUnavailableException("Billing Service indisponible. Réessayez plus tard.");
        }
        return plans.stream()
                .filter(p -> Boolean.TRUE.equals(p.active()) && category.equals(p.category()))
                .filter(p -> p.validFrom() != null && !p.validFrom().isAfter(monthEnd))
                .filter(p -> p.tiers() != null && !p.tiers().isEmpty())
                .max(Comparator.comparing(TariffPlanDto::validFrom))
                .orElseThrow(() -> new UnprocessableException("Aucun plan tarifaire actif pour la catégorie " + category));
    }

    // chaque tranche est facturee a son prix
    private BigDecimal tiersAmount(TariffPlanDto plan, BigDecimal total) {
        BigDecimal amount = BigDecimal.ZERO;
        BigDecimal start = BigDecimal.ZERO;
        List<TierDto> tiers = plan.tiers().stream().sorted(Comparator.comparing(TierDto::tierOrder)).toList();
        for (TierDto tier : tiers) {
            BigDecimal end = tier.toM3() == null ? total : tier.toM3().min(total);
            if (end.compareTo(start) > 0) {
                amount = amount.add(end.subtract(start).multiply(tier.pricePerM3()));
                start = end;
            }
        }
        return amount.setScale(3, RoundingMode.HALF_UP);
    }
}
