package com.aquasentinel.servicebatiments.health;

import com.aquasentinel.servicebatiments.health.HealthBlocks.*;
import com.aquasentinel.servicebatiments.health.client.HealthBillingClient;
import com.aquasentinel.servicebatiments.health.client.HealthLeakClient;
import com.aquasentinel.servicebatiments.health.client.HealthMaintenanceClient;
import com.aquasentinel.servicebatiments.health.client.HealthWaterClient;
import com.fasterxml.jackson.databind.JsonNode;
import entity.Building;
import entity.enums.BuildingType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import service.BuildingService;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class BuildingHealthService {

    private static final Logger log = LoggerFactory.getLogger(BuildingHealthService.class);

    static final String OK = "OK";
    static final String DOWN = "INDISPONIBLE";
    static final String EMPTY = "AUCUNE_DONNEE";

    private static final int WINDOW_DAYS = 30;     // période analysée
    private static final int OVERDUE_HOURS = 72;   // intervention ouverte depuis plus de 72 h = en retard
    private static final Set<String> OPEN_LEAK = Set.of("NEW", "VERIFIED");
    private static final Set<String> CLOSED_MAINTENANCE = Set.of("COMPLETED", "CANCELLED", "DONE", "CLOSED");
    private static final Set<String> UNPAID = Set.of("UNPAID", "ISSUED", "PENDING", "OVERDUE", "SENT", "LATE");

    private final BuildingService buildingService;
    private final HealthWaterClient waterClient;
    private final HealthLeakClient leakClient;
    private final HealthMaintenanceClient maintenanceClient;
    private final HealthBillingClient billingClient;

    public BuildingHealthService(BuildingService buildingService, HealthWaterClient waterClient,
                                 HealthLeakClient leakClient, HealthMaintenanceClient maintenanceClient,
                                 HealthBillingClient billingClient) {
        this.buildingService = buildingService;
        this.waterClient = waterClient;
        this.leakClient = leakClient;
        this.maintenanceClient = maintenanceClient;
        this.billingClient = billingClient;
    }

    /** Point d'entrée : lit le bâtiment dans la base de Building (aucun appel externe ici). */
    public BuildingHealth start(Long id) {
        Building b;
        try {
            b = buildingService.getBuildingById(id);
        } catch (Exception e) {
            log.warn("[G1] Bâtiment {} introuvable : {}", id, e.getMessage());
            return null;
        }
        if (b == null) return null;
        Integer occ = b.getOccupantsCount();
        Double norm = (occ == null || occ <= 0) ? null
                : r2(occ * normLitersPerPerson(b.getType()) / 1000.0);
        return new BuildingHealth(b.getId(), b.getName(), b.getType(), occ, norm);
    }

    // ---------- Blocs chargés à la demande (un appel par service, au plus) ----------

    public synchronized ConsumptionHealth consumption(BuildingHealth h) {
        if (h.consumption == null) h.consumption = loadConsumption(h);
        return h.consumption;
    }

    public synchronized LeakHealth leaks(BuildingHealth h) {
        if (h.leaks == null) h.leaks = loadLeaks(h);
        return h.leaks;
    }

    public synchronized MaintenanceHealth maintenance(BuildingHealth h) {
        if (h.maintenance == null) h.maintenance = loadMaintenance(h);
        return h.maintenance;
    }

    public synchronized BillingHealth billing(BuildingHealth h) {
        if (h.billing == null) h.billing = loadBilling(h);
        return h.billing;
    }

    // ---------- Score, note, actions (ont besoin des 4 blocs) ----------

    public int score(BuildingHealth h) {
        int score = 100;
        ConsumptionHealth c = consumption(h);
        LeakHealth l = leaks(h);
        MaintenanceHealth m = maintenance(h);
        BillingHealth b = billing(h);

        if (OK.equals(c.source()) && c.vsNormPct() != null && c.vsNormPct() > 0) {
            score -= (int) Math.min(30, Math.round(c.vsNormPct() / 2));          // surconsommation
        }
        if (OK.equals(l.source())) {
            score -= Math.min(50, 10 * (l.open() - l.critical()) + 25 * l.critical()); // fuites
        }
        if (OK.equals(m.source())) {
            score -= Math.min(20, 10 * m.overdue());                              // retards
        }
        if (OK.equals(b.source())) {
            int penalty = 0;
            if (b.unpaidTnd() != null && b.unpaidTnd() > 0) penalty += 5;        // impayés
            if (b.trendPct() != null && b.trendPct() > 20) penalty += 5;         // facture en hausse
            score -= penalty;
        }
        score = Math.max(0, score);
        // Règle métier : une fuite critique ouverte interdit une note supérieure à D
        if (OK.equals(l.source()) && l.critical() > 0) score = Math.min(score, 54);
        return score;
    }

    public String grade(BuildingHealth h) {
        int s = score(h);
        if (s >= 85) return "A";
        if (s >= 70) return "B";
        if (s >= 55) return "C";
        if (s >= 40) return "D";
        return "E";
    }

    public List<String> actions(BuildingHealth h) {
        ConsumptionHealth c = consumption(h);
        LeakHealth l = leaks(h);
        MaintenanceHealth m = maintenance(h);
        BillingHealth b = billing(h);

        List<String> a = new ArrayList<>();
        if (OK.equals(l.source()) && l.critical() > 0) {
            a.add(l.critical() + " fuite(s) critique(s) ouverte(s) : intervention urgente");
        }
        if (OK.equals(l.source()) && l.open() > 0 && OK.equals(m.source()) && m.active() == 0) {
            a.add("Fuite ouverte sans intervention : planifier une intervention");
        }
        if (OK.equals(m.source()) && m.overdue() > 0) {
            a.add(m.overdue() + " intervention(s) en retard : relancer le technicien");
        }
        if (OK.equals(c.source()) && c.vsNormPct() != null && c.vsNormPct() > 30) {
            a.add("Consommation " + Math.round(c.vsNormPct()) + " % au-dessus de la norme : audit des équipements");
        }
        if (OK.equals(b.source()) && b.unpaidTnd() != null && b.unpaidTnd() > 0) {
            a.add(b.unpaidTnd() + " DT impayés : relancer le gestionnaire");
        }
        if (OK.equals(b.source()) && b.trendPct() != null && b.trendPct() > 20) {
            a.add("Facture en hausse de " + Math.round(b.trendPct()) + " % : vérifier l'origine");
        }
        if (a.isEmpty()) a.add("Aucune action urgente : bâtiment en bonne santé");

        List<String> top = new ArrayList<>(a.subList(0, Math.min(3, a.size())));
        if (DOWN.equals(c.source())) top.add("Données de consommation indisponibles : bilan partiel");
        if (DOWN.equals(l.source())) top.add("Données de fuites indisponibles : bilan partiel");
        if (DOWN.equals(m.source())) top.add("Données de maintenance indisponibles : bilan partiel");
        if (DOWN.equals(b.source())) top.add("Données de facturation indisponibles : bilan partiel");
        return top;
    }

    public int availableSources(BuildingHealth h) {
        int n = 0;
        if (!DOWN.equals(consumption(h).source())) n++;
        if (!DOWN.equals(leaks(h).source())) n++;
        if (!DOWN.equals(maintenance(h).source())) n++;
        if (!DOWN.equals(billing(h).source())) n++;
        return n;
    }

    // ---------- Chargement de chaque bloc ----------

    private ConsumptionHealth loadConsumption(BuildingHealth h) {
        log.info("[G1] Appel de service-consommation (bâtiment {})", h.getBuildingId());
        List<JsonNode> items;
        try {
            items = HealthJson.items(waterClient.measurements(h.getBuildingId()));
        } catch (Exception e) {
            log.warn("[G1] service-consommation indisponible : {}", e.getMessage());
            return new ConsumptionHealth(DOWN, null, null, null, null, null, null);
        }
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime since = now.minusDays(WINDOW_DAYS);
        LocalDateTime mid = now.minusDays(WINDOW_DAYS / 2);

        List<JsonNode> rows = items.stream()
                .filter(x -> h.getBuildingId().equals(HealthJson.lng(x, "buildingId")))
                .filter(x -> !"INVALID".equals(HealthJson.text(x, "status")))
                .filter(x -> HealthJson.num(x, "consumptionM3", "consumption", "volumeM3") != null)
                .filter(x -> {
                    LocalDateTime d = measuredAt(x);
                    return d != null && d.isAfter(since);
                })
                .toList();
        double normLpp = normLitersPerPerson(h.getBuildingType());
        if (rows.isEmpty()) {
            return new ConsumptionHealth(EMPTY, 0, null, null, normLpp, null, null);
        }

        double avgDaily = dailyAverage(rows);
        Integer occ = h.getOccupants();
        Double lpp = (occ == null || occ <= 0) ? null : avgDaily * 1000 / occ;
        Double vsNorm = lpp == null ? null : (lpp - normLpp) / normLpp * 100;

        List<JsonNode> recent = rows.stream().filter(x -> measuredAt(x).isAfter(mid)).toList();
        List<JsonNode> previous = rows.stream().filter(x -> !measuredAt(x).isAfter(mid)).toList();
        Double trend = null;
        if (!recent.isEmpty() && !previous.isEmpty()) {
            double prev = dailyAverage(previous);
            if (prev > 0) trend = (dailyAverage(recent) - prev) / prev * 100;
        }
        return new ConsumptionHealth(OK, rows.size(), r2(avgDaily), r2n(lpp), normLpp, r2n(vsNorm), r2n(trend));
    }

    private LeakHealth loadLeaks(BuildingHealth h) {
        log.info("[G1] Appel de service-detection-fuites (bâtiment {})", h.getBuildingId());
        List<JsonNode> items;
        try {
            items = HealthJson.items(leakClient.leaks());
        } catch (Exception e) {
            log.warn("[G1] service-detection-fuites indisponible : {}", e.getMessage());
            return new LeakHealth(DOWN, null, null, null);
        }
        List<JsonNode> open = items.stream()
                .filter(x -> h.getBuildingId().equals(HealthJson.lng(x, "buildingId")))
                .filter(x -> OPEN_LEAK.contains(String.valueOf(HealthJson.text(x, "status"))))
                .toList();
        int critical = (int) open.stream()
                .filter(x -> "CRITICAL".equals(HealthJson.text(x, "riskLevel")))
                .count();
        double loss = open.stream()
                .mapToDouble(x -> {
                    Double v = HealthJson.num(x, "estimatedLossM3Day");
                    return v == null ? 0 : v;
                })
                .sum();
        return new LeakHealth(OK, open.size(), critical, r2(loss));
    }

    private MaintenanceHealth loadMaintenance(BuildingHealth h) {
        log.info("[G1] Appel de service-interventions (bâtiment {})", h.getBuildingId());
        List<JsonNode> items;
        try {
            items = HealthJson.items(maintenanceClient.requests());
        } catch (Exception e) {
            log.warn("[G1] service-interventions indisponible : {}", e.getMessage());
            return new MaintenanceHealth(DOWN, null, null);
        }
        LocalDateTime now = LocalDateTime.now();
        List<JsonNode> active = items.stream()
                .filter(x -> h.getBuildingId().equals(HealthJson.lng(x, "buildingId")))
                .filter(x -> !CLOSED_MAINTENANCE.contains(String.valueOf(HealthJson.text(x, "status"))))
                .toList();
        int overdue = (int) active.stream().filter(x -> {
            LocalDateTime due = HealthJson.date(x, "dueDate", "plannedDate", "deadline", "slaDeadline");
            if (due != null) return due.isBefore(now);
            LocalDateTime created = HealthJson.date(x, "createdAt", "requestedAt", "createdDate");
            return created != null && Duration.between(created, now).toHours() > OVERDUE_HOURS;
        }).count();
        return new MaintenanceHealth(OK, active.size(), overdue);
    }

    private BillingHealth loadBilling(BuildingHealth h) {
        log.info("[G1] Appel de service-facturation (bâtiment {})", h.getBuildingId());
        List<JsonNode> items;
        try {
            items = HealthJson.items(billingClient.invoices(h.getBuildingId()));
        } catch (Exception e) {
            log.warn("[G1] service-facturation indisponible : {}", e.getMessage());
            return new BillingHealth(DOWN, null, null, null, null);
        }
        List<JsonNode> invoices = items.stream()
                .filter(x -> h.getBuildingId().equals(HealthJson.lng(x, "buildingId")))
                .sorted(Comparator.comparing((JsonNode x) -> invoiceDate(x),
                        Comparator.nullsFirst(Comparator.<LocalDateTime>naturalOrder())))
                .toList();
        if (invoices.isEmpty()) return new BillingHealth(EMPTY, 0, null, 0.0, null);

        double unpaid = invoices.stream().filter(this::isUnpaid).mapToDouble(this::amount).sum();
        double last = amount(invoices.get(invoices.size() - 1));
        Double trend = null;
        int from = Math.max(0, invoices.size() - 4);
        List<JsonNode> previous = invoices.subList(from, invoices.size() - 1);
        if (!previous.isEmpty()) {
            double avg = previous.stream().mapToDouble(this::amount).average().orElse(0);
            if (avg > 0) trend = (last - avg) / avg * 100;
        }
        return new BillingHealth(OK, invoices.size(), r2(last), r2(unpaid), r2n(trend));
    }

    // ---------- Outils ----------

    private static double normLitersPerPerson(BuildingType t) {
        if (t == null) return 100;
        return switch (t) {
            case HOUSE, APARTMENT_BUILDING -> 150;
            case HOTEL -> 300;
            case OFFICE -> 50;
            case FACTORY -> 200;
            case PUBLIC_BUILDING -> 40;
            default -> 100;
        };
    }

    private static LocalDateTime measuredAt(JsonNode x) {
        return HealthJson.date(x, "measuredAt", "readingDate", "date");
    }

    /** Consommation totale divisée par le nombre de jours distincts avec un relevé. */
    private static double dailyAverage(List<JsonNode> rows) {
        double total = rows.stream()
                .mapToDouble(x -> HealthJson.num(x, "consumptionM3", "consumption", "volumeM3"))
                .sum();
        long days = rows.stream().map(x -> measuredAt(x).toLocalDate()).distinct().count();
        return total / Math.max(1, days);
    }

    private LocalDateTime invoiceDate(JsonNode x) {
        return HealthJson.date(x, "issuedAt", "issueDate", "periodEnd", "billingPeriodEnd", "createdAt");
    }

    private double amount(JsonNode x) {
        Double v = HealthJson.num(x, "totalAmountTnd", "totalAmount", "amountTnd", "totalTtc", "total", "amount");
        return v == null ? 0 : v;
    }

    private boolean isUnpaid(JsonNode x) {
        JsonNode paid = HealthJson.first(x, "paid", "isPaid");
        if (paid != null && paid.isBoolean()) return !paid.asBoolean();
        String s = HealthJson.text(x, "status", "paymentStatus");
        return s != null && UNPAID.contains(s.toUpperCase());
    }

    private static double r2(double v) {
        return Math.round(v * 100) / 100.0;
    }

    private static Double r2n(Double v) {
        return v == null ? null : r2(v);
    }
}
