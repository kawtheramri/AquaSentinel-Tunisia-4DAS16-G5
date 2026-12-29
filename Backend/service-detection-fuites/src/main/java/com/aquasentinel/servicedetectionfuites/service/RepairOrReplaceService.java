package com.aquasentinel.servicedetectionfuites.service;

import com.aquasentinel.servicedetectionfuites.client.BillingClient;
import com.aquasentinel.servicedetectionfuites.client.JsonFields;
import com.aquasentinel.servicedetectionfuites.client.MaintenanceHistoryClient;
import com.aquasentinel.servicedetectionfuites.client.SparePartsClient;
import com.aquasentinel.servicedetectionfuites.model.DetectionStatus;
import com.aquasentinel.servicedetectionfuites.model.LeakDetection;
import com.aquasentinel.servicedetectionfuites.repository.LeakDetectionRepository;
import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class RepairOrReplaceService {

    private static final int WINDOW_DAYS = 365;               // historique analysé : 12 mois
    private static final double DEFAULT_WATER_PRICE_TND = 1.5; // si Billing ne donne pas de prix
    private static final double TRIP_COST_TND = 60.0;          // coût d'un déplacement de technicien
    private static final double DEFAULT_LEAK_DAYS = 3.0;       // durée supposée d'une fuite clôturée sans date de fin
    private static final double PAYBACK_LIMIT_MONTHS = 24.0;   // au-delà, le remplacement n'est pas rentable

    private final LeakDetectionRepository leakRepo;
    private final MaintenanceHistoryClient maintenanceClient;
    private final SparePartsClient sparePartsClient;
    private final BillingClient billingClient;

    public Result analyze(Long buildingId, Double waterPriceParam, Double replacementParam) {
        Map<String, String> sources = new LinkedHashMap<>();
        Map<String, String> assumptions = new LinkedHashMap<>();
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime since = now.minusDays(WINDOW_DAYS);

        // 1. Historique des fuites du bâtiment (MongoDB), sans les fausses alertes
        List<LeakDetection> leaks = leakRepo.findByBuildingId(buildingId).stream()
                .filter(l -> l.getDetectedAt() != null && l.getDetectedAt().isAfter(since))
                .filter(l -> l.getStatus() == null || !l.getStatus().name().contains("FALSE"))
                .sorted(Comparator.comparing(LeakDetection::getDetectedAt))
                .toList();

        // 2. Interventions du bâtiment (Maintenance)
        List<JsonNode> interventions = List.of();
        try {
            interventions = JsonFields.items(maintenanceClient.findAll()).stream()
                    .filter(r -> buildingId.equals(JsonFields.lng(r, "buildingId")))
                    .filter(r -> {
                        LocalDateTime c = JsonFields.date(r, "createdAt", "requestedAt", "createdDate");
                        return c == null || c.isAfter(since);
                    })
                    .toList();
            sources.put("maintenance", "OK");
        } catch (Exception e) {
            log.warn("Appel à service-interventions impossible : {}", e.getMessage());
            sources.put("maintenance", "INDISPONIBLE");
        }

        // 3. Catalogue des pièces (Spare Parts)
        List<JsonNode> parts = List.of();
        try {
            parts = JsonFields.items(sparePartsClient.findAll());
            sources.put("spareParts", "OK");
        } catch (Exception e) {
            log.warn("Appel à service-pieces-rechange impossible : {}", e.getMessage());
            sources.put("spareParts", "INDISPONIBLE");
        }

        // 4. Prix du m³ (Billing)
        double waterPrice = DEFAULT_WATER_PRICE_TND;
        if (waterPriceParam != null && waterPriceParam > 0) {
            waterPrice = waterPriceParam;
            assumptions.put("waterPrice", "PARAMETRE");
            sources.put("billing", "NON_APPELE");
        } else {
            try {
                Double p = JsonFields.items(billingClient.findAllTariffs()).stream()
                        .map(this::priceOf)
                        .filter(Objects::nonNull)
                        .findFirst().orElse(null);
                sources.put("billing", "OK");
                if (p != null && p > 0) {
                    waterPrice = p;
                    assumptions.put("waterPrice", "BILLING");
                } else {
                    assumptions.put("waterPrice", "DEFAUT_1.5_TND");
                }
            } catch (Exception e) {
                log.warn("Appel à service-facturation impossible : {}", e.getMessage());
                sources.put("billing", "INDISPONIBLE");
                assumptions.put("waterPrice", "DEFAUT_1.5_TND");
            }
        }

        // 5. Ce que les fuites ont déjà coûté
        double waterLost = 0;
        for (LeakDetection l : leaks) {
            double perDay = l.getEstimatedLossM3Day() == null ? 0 : l.getEstimatedLossM3Day();
            waterLost += perDay * durationDays(l, interventions, now);
        }
        double waterCost = waterLost * waterPrice;

        double partsCost = 0;
        for (JsonNode r : interventions) {
            // 5a. Si l'intervention expose la pièce utilisée, on recalcule au prix catalogue
            String ref = JsonFields.text(r, "partReference", "partRef", "partId", "sparePartId");
            Double cost = null;
            if (ref != null) {
                Double price = parts.stream()
                        .filter(p -> ref.equalsIgnoreCase(JsonFields.text(p, "reference", "ref", "code"))
                                || ref.equals(JsonFields.text(p, "id")))
                        .map(p -> JsonFields.num(p, "unitPrice", "price", "unitCost"))
                        .filter(Objects::nonNull)
                        .findFirst().orElse(null);
                Double qty = JsonFields.num(r, "partQuantity", "quantity");
                if (price != null) cost = price * (qty == null ? 1 : qty);
            }
            // 5b. Sinon, on prend le montant déjà calculé par Maintenance (champ partsCost)
            if (cost == null) cost = JsonFields.num(r, "partsCost", "partsCostTnd", "partCost");
            if (cost != null) partsCost += cost;
        }
        double tripsCost = interventions.size() * TRIP_COST_TND;
        double costSoFar = waterCost + partsCost + tripsCost;

        // 6. Récidive : intervalle entre fuites et tendance
        List<Double> intervals = new ArrayList<>();
        for (int i = 1; i < leaks.size(); i++) {
            intervals.add(Duration.between(leaks.get(i - 1).getDetectedAt(),
                    leaks.get(i).getDetectedAt()).toHours() / 24.0);
        }
        Double avgInterval = intervals.isEmpty() ? null
                : intervals.stream().mapToDouble(Double::doubleValue).average().orElse(0);
        String trend;
        if (intervals.size() < 2) {
            trend = "INSUFFISANT";
        } else {
            double firstGap = intervals.get(0);
            double lastGap = intervals.get(intervals.size() - 1);
            trend = lastGap < firstGap * 0.75 ? "EN_BAISSE"
                    : lastGap > firstGap * 1.25 ? "EN_HAUSSE" : "STABLE";
        }

        // 7. Projection sur les 12 prochains mois
        double monthsObserved = leaks.isEmpty() ? 12
                : Math.min(12, Math.max(1,
                    Duration.between(leaks.get(0).getDetectedAt(), now).toDays() / 30.0));
        double monthlyCost = costSoFar / monthsObserved;
        if ("EN_BAISSE".equals(trend)) monthlyCost *= 1.25; // intervalles qui raccourcissent = fuites qui s'accélèrent
        double projected = monthlyCost * 12;

        // 8. Coût du remplacement (Spare Parts)
        Double replacementCost = null;
        Double kitStock = null;
        if (replacementParam != null && replacementParam > 0) {
            replacementCost = replacementParam;
            assumptions.put("replacementCost", "PARAMETRE");
        } else {
            Optional<JsonNode> kit = parts.stream()
                    .filter(p -> ((JsonFields.text(p, "name", "label") == null ? ""
                                    : JsonFields.text(p, "name", "label")) + " "
                            + (JsonFields.text(p, "reference", "ref", "code") == null ? ""
                                    : JsonFields.text(p, "reference", "ref", "code")))
                            .toUpperCase().contains("KIT"))
                    .max(Comparator.comparingDouble(p -> {
                        Double v = JsonFields.num(p, "unitPrice", "price", "unitCost");
                        return v == null ? 0 : v;
                    }));
            if (kit.isPresent()) {
                replacementCost = JsonFields.num(kit.get(), "unitPrice", "price", "unitCost");
                kitStock = JsonFields.num(kit.get(),
                        "quantityInStock", "stockQuantity", "quantity", "availableQuantity");
                assumptions.put("replacementCost", "KIT_SPARE_PARTS");
            } else {
                Double max = parts.stream()
                        .map(p -> JsonFields.num(p, "unitPrice", "price", "unitCost"))
                        .filter(Objects::nonNull)
                        .max(Double::compare).orElse(null);
                if (max != null) {
                    replacementCost = max * 2;
                    assumptions.put("replacementCost", "ESTIMATION_2x_PIECE_LA_PLUS_CHERE");
                } else {
                    assumptions.put("replacementCost", "INCONNU");
                }
            }
        }
        Double replacementTotal = replacementCost == null ? null : replacementCost + TRIP_COST_TND;
        Double payback = (replacementTotal == null || monthlyCost <= 0) ? null
                : replacementTotal / monthlyCost;

        // 9. Décision
        int n = leaks.size();
        String decision;
        String argument;
        if (n <= 1) {
            decision = "REPARER";
            argument = n == 0 ? "Aucune fuite sur 12 mois"
                    : "Incident isolé : une seule fuite sur 12 mois";
        } else if (payback == null) {
            decision = "REPARER_ET_SURVEILLER";
            argument = n + " fuites en 12 mois, mais le coût de remplacement est inconnu";
        } else if (payback <= PAYBACK_LIMIT_MONTHS) {
            if (kitStock != null && kitStock <= 0) {
                decision = "REMPLACER_APPROVISIONNER";
                argument = "Remplacement rentabilisé en " + r1(payback)
                        + " mois, mais le kit est en rupture : lancer l'approvisionnement";
            } else if ("EN_BAISSE".equals(trend)) {
                decision = "REMPLACER_EN_PRIORITE";
                argument = n + " fuites en 12 mois, intervalle en baisse ; remplacement rentabilisé en "
                        + r1(payback) + " mois";
            } else {
                decision = "REMPLACER";
                argument = n + " fuites en 12 mois ; remplacement rentabilisé en " + r1(payback) + " mois";
            }
        } else {
            decision = "REPARER_ET_SURVEILLER";
            argument = "Récidive, mais remplacement rentabilisé seulement en " + r1(payback)
                    + " mois (plus de 24)";
        }

        return new Result(buildingId, decision, argument, n, r2(avgInterval), trend,
                r2(waterLost), r2(waterPrice), r2(waterCost), interventions.size(),
                r2(partsCost), r2(tripsCost), r2(costSoFar), r2(monthlyCost), r2(projected),
                r2(replacementTotal), kitStock, r2(payback), sources, assumptions);
    }

    /** Durée d'une fuite en jours : fin d'intervention, maintenant si elle est ouverte, sinon 3 jours. */
    private double durationDays(LeakDetection l, List<JsonNode> interventions, LocalDateTime now) {
        LocalDateTime end = null;
        String leakId = String.valueOf(l.getId());
        for (JsonNode r : interventions) {
            if (!leakId.equals(JsonFields.text(r, "leakDetectionId", "leakId"))) continue;
            String st = JsonFields.text(r, "status");
            if ("COMPLETED".equals(st) || "DONE".equals(st) || "CLOSED".equals(st)) {
                end = JsonFields.date(r, "completedAt", "closedAt", "updatedAt");
            }
        }
        if (end == null) {
            boolean open = l.getStatus() == DetectionStatus.NEW || l.getStatus() == DetectionStatus.VERIFIED;
            end = open ? now : l.getDetectedAt().plusHours((long) (DEFAULT_LEAK_DAYS * 24));
        }
        return Math.max(0.1, Duration.between(l.getDetectedAt(), end).toHours() / 24.0);
    }

    /** Prix du m³ d'un plan tarifaire : champ direct, sinon première tranche avec un prix > 0. */
    private Double priceOf(JsonNode t) {
        Double p = JsonFields.num(t, "pricePerM3", "pricePerCubicMeter", "unitPrice", "price", "rate");
        if (p != null && p > 0) return p;
        JsonNode tranches = JsonFields.first(t, "tranches", "brackets", "tiers");
        if (tranches != null && tranches.isArray()) {
            for (JsonNode tier : tranches) {
                Double v = JsonFields.num(tier, "pricePerM3", "pricePerCubicMeter",
                        "unitPrice", "price", "rate");
                if (v != null && v > 0) return v;
            }
        }
        return null;
    }

    private static Double r2(Double v) {
        return v == null ? null : Math.round(v * 100) / 100.0;
    }

    private static double r1(double v) {
        return Math.round(v * 10) / 10.0;
    }

    @Schema(name = "RepairOrReplaceResult", description = "Décision réparer ou remplacer")
    public record Result(Long buildingId, String decision, String argument,
                         int leaksLast12Months, Double averageIntervalDays, String intervalTrend,
                         Double waterLostM3, Double waterPriceTndPerM3, Double waterCostTnd,
                         int interventions, Double partsCostTnd, Double tripsCostTnd,
                         Double costSoFarTnd, Double monthlyCostTnd, Double projectedNext12MonthsTnd,
                         Double replacementCostTnd, Double kitStock, Double paybackMonths,
                         Map<String, String> sources, Map<String, String> assumptions) {}
}
