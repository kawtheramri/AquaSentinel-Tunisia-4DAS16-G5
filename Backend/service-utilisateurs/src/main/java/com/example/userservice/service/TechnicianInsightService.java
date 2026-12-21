package com.example.userservice.service;

import com.example.userservice.client.BuildingGateway;
import com.example.userservice.client.LeakClient;
import com.example.userservice.client.MaintenanceClient;
import com.example.userservice.dto.Insights;
import com.example.userservice.dto.Remote;
import com.example.userservice.dto.Responses;
import com.example.userservice.entity.*;
import com.example.userservice.exception.ApiException;
import com.example.userservice.messaging.UserEvents;
import com.example.userservice.repository.UserRepository;
import feign.FeignException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.*;

/**
 * Fonctionnalités synchrones du User Service qui appellent d'autres microservices (OpenFeign + Eureka).
 *
 * S1 workload           : User + Maintenance
 * S2 deactivateSafely   : User + Maintenance
 * S3 recommend          : User + Building (GraphQL) + Leak Detection + Maintenance
 * S4 performanceReport  : User + Maintenance + Leak Detection + Building (GraphQL)
 */
@Service
public class TechnicianInsightService {

    private static final Logger log = LoggerFactory.getLogger(TechnicianInsightService.class);

    private final UserRepository users;
    private final MaintenanceClient maintenance;
    private final LeakClient leaks;
    private final BuildingGateway buildings;
    private final ApplicationEventPublisher events;

    public TechnicianInsightService(UserRepository users, MaintenanceClient maintenance, LeakClient leaks,
                                    BuildingGateway buildings, ApplicationEventPublisher events) {
        this.users = users;
        this.maintenance = maintenance;
        this.leaks = leaks;
        this.buildings = buildings;
        this.events = events;
    }

    // ------------------------------------------------------------------
    // S1 – Charge de travail d'un technicien (1 microservice : Maintenance)
    // ------------------------------------------------------------------
    @Transactional(readOnly = true)
    public Insights.Workload workload(Long technicianId) {
        User technician = technician(technicianId);
        List<Remote.MaintenanceRequest> all = allRequestsOrFail();
        LocalDate today = LocalDate.now();

        List<Remote.MaintenanceRequest> active = WorkloadCalculator.activeFor(technicianId, all);
        int score = WorkloadCalculator.score(active);
        String level = WorkloadCalculator.level(score);
        int overdue = WorkloadCalculator.overdue(active, today);
        int inProgress = (int) active.stream().filter(r -> "IN_PROGRESS".equals(r.status())).count();
        LocalDate next = active.stream().map(Remote.MaintenanceRequest::scheduledDate).filter(Objects::nonNull)
                .filter(d -> !d.isBefore(today)).min(Comparator.naturalOrder()).orElse(null);
        int completed = (int) all.stream().filter(r -> "COMPLETED".equals(r.status()) && r.activeFor(technicianId)).count();

        Availability declared = technician.getTechnicianProfile().getAvailability();
        boolean consistent = !(declared == Availability.AVAILABLE && "OVERLOADED".equals(level))
                && !(declared == Availability.BUSY && "FREE".equals(level));

        String recommendation;
        if (overdue > 0) recommendation = overdue + " intervention(s) en retard : replanifier ou réaffecter en priorité.";
        else if ("OVERLOADED".equals(level)) recommendation = "Technicien surchargé : ne plus lui affecter de nouvelle intervention et passer sa disponibilité à BUSY.";
        else if (!consistent && declared == Availability.BUSY) recommendation = "Aucune intervention active : la disponibilité peut repasser à AVAILABLE.";
        else if ("FREE".equals(level)) recommendation = "Technicien libre : peut recevoir une intervention urgente.";
        else recommendation = "Charge maîtrisée.";

        return new Insights.Workload(technicianId, fullName(technician), declared, active.size(), inProgress, overdue,
                WorkloadCalculator.byPriority(active), score, level, next, completed, consistent, recommendation);
    }

    // ------------------------------------------------------------------
    // S2 – Désactivation sécurisée d'un compte (1 microservice : Maintenance)
    // ------------------------------------------------------------------
    @Transactional
    public Insights.SafeDeactivation deactivateSafely(Long userId) {
        User user = users.findById(userId).orElseThrow(() -> ApiException.notFound("Utilisateur"));
        if (user.getStatus() == UserStatus.INACTIVE) throw ApiException.conflict("Le compte est déjà inactif");

        int toReassign = 0;
        if (user.getRole().getName() == RoleName.TECHNICIAN) {
            // On ne peut pas désactiver un technicien sans savoir s'il est sur le terrain : Maintenance est obligatoire.
            List<Remote.MaintenanceRequest> active = WorkloadCalculator.activeFor(userId, allRequestsOrFail());
            long inProgress = active.stream().filter(r -> "IN_PROGRESS".equals(r.status())).count();
            if (inProgress > 0) {
                throw ApiException.conflict("Désactivation refusée : le technicien a " + inProgress
                        + " intervention(s) en cours. Terminez-les ou réaffectez-les d'abord.");
            }
            toReassign = active.size();
            user.getTechnicianProfile().setAvailability(Availability.UNAVAILABLE);
            // Async : Maintenance réaffecte les interventions planifiées de ce technicien
            events.publishEvent(UserEvents.TechnicianUnavailable.of(userId, UserEvents.Reason.DEACTIVATED, LocalDate.now(), null));
        }
        user.deactivate();
        // Async : Building remet les bâtiments d'un gestionnaire désactivé à l'état TO_ASSIGN
        events.publishEvent(UserEvents.UserDeactivated.of(user, "SAFE_DEACTIVATION"));

        String message = toReassign == 0
                ? "Compte désactivé."
                : "Compte désactivé. " + toReassign + " intervention(s) planifiée(s) vont être réaffectées par le service Maintenance.";
        return new Insights.SafeDeactivation(Responses.user(user), toReassign, message);
    }

    // ------------------------------------------------------------------
    // S3 – Meilleur technicien pour un bâtiment (Building + Leak Detection + Maintenance)
    // ------------------------------------------------------------------
    @Transactional(readOnly = true)
    public Insights.Recommendation recommend(Long buildingId, String speciality) {
        List<String> degraded = new ArrayList<>();

        // 1) Building (obligatoire) : le bâtiment doit exister et être actif
        Remote.Building building;
        try {
            building = buildings.findById(buildingId)
                    .orElseThrow(() -> ApiException.notFound("Bâtiment " + buildingId));
        } catch (FeignException e) {
            log.warn("Building indisponible : {}", e.getMessage());
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Service Bâtiments indisponible");
        }
        if ("INACTIVE".equals(building.status())) {
            throw ApiException.conflict("Le bâtiment " + building.code() + " est inactif");
        }

        // 2) Leak Detection (optionnel) : gravité des fuites ouvertes du bâtiment
        String highestRisk = "UNKNOWN";
        int activeLeaks = 0;
        double loss = 0;
        try {
            List<Remote.Leak> open = leaks.findByBuilding(buildingId).stream()
                    .filter(l -> "NEW".equals(l.status()) || "VERIFIED".equals(l.status())).toList();
            activeLeaks = open.size();
            loss = open.stream().map(Remote.Leak::estimatedLossM3Day).filter(Objects::nonNull).mapToDouble(Double::doubleValue).sum();
            highestRisk = open.stream().map(Remote.Leak::riskLevel).filter(Objects::nonNull)
                    .max(Comparator.comparingInt(TechnicianInsightService::riskRank)).orElse("NONE");
        } catch (FeignException e) {
            degraded.add("service-detection-fuites");
        }

        // 3) Maintenance (optionnel) : charge actuelle et historique sur ce bâtiment
        List<Remote.MaintenanceRequest> requests = List.of();
        try {
            requests = maintenance.findAll();
        } catch (FeignException e) {
            degraded.add("service-interventions");
        }

        LocalDate today = LocalDate.now();
        boolean urgentLeak = riskRank(highestRisk) >= riskRank("HIGH");
        List<Insights.Candidate> candidates = new ArrayList<>();
        for (User u : users.findActiveTechnicians()) {
            TechnicianProfile p = u.getTechnicianProfile();
            if (p == null || p.getAvailability() == Availability.UNAVAILABLE || p.onLeave(today)) continue;

            List<String> reasons = new ArrayList<>();
            int score = 100;
            if (matches(p.getServiceZone(), building.city())) { score += 30; reasons.add("Zone d'intervention = " + building.city()); }
            if (p.getAvailability() == Availability.AVAILABLE) { score += 20; reasons.add("Disponible"); }
            else { score -= 20; reasons.add("Occupé (BUSY)"); }

            List<Remote.MaintenanceRequest> active = WorkloadCalculator.activeFor(u.getId(), requests);
            int workload = WorkloadCalculator.score(active);
            score -= workload * 8;
            if (workload > 0) reasons.add("Charge actuelle : " + workload + " point(s)");

            if (speciality != null && !speciality.isBlank() && matches(p.getSpeciality(), speciality)) {
                score += 25; reasons.add("Spécialité demandée : " + p.getSpeciality());
            }
            if (urgentLeak && matches(p.getSpeciality(), "plomb")) {
                score += 15; reasons.add("Plombier pour une fuite " + highestRisk);
            }
            boolean knowsBuilding = requests.stream().anyMatch(r -> buildingId.equals(r.buildingId())
                    && "COMPLETED".equals(r.status()) && r.safeAssignments().stream().anyMatch(a -> u.getId().equals(a.technicianId())));
            if (knowsBuilding) { score += 10; reasons.add("Connaît déjà le bâtiment"); }

            candidates.add(new Insights.Candidate(u.getId(), fullName(u), p.getSpeciality(), p.getServiceZone(),
                    p.getAvailability(), workload, score, reasons));
        }
        candidates.sort(Comparator.comparingInt(Insights.Candidate::score).reversed());

        String urgency = switch (highestRisk) {
            case "CRITICAL" -> "IMMEDIATE";
            case "HIGH" -> "WITHIN_24H";
            case "MEDIUM" -> "WITHIN_72H";
            case "UNKNOWN" -> "UNKNOWN";
            default -> "PLANNED";
        };
        return new Insights.Recommendation(buildingId, building.name(), building.city(), urgency, highestRisk,
                activeLeaks, round(loss), candidates.stream().limit(3).toList(), degraded);
    }

    // ------------------------------------------------------------------
    // S4 – Rapport de performance d'un technicien (Maintenance + Leak Detection + Building)
    // ------------------------------------------------------------------
    @Transactional(readOnly = true)
    public Insights.PerformanceReport performanceReport(Long technicianId) {
        User technician = technician(technicianId);
        List<String> degraded = new ArrayList<>();

        // 1) Maintenance (obligatoire) : interventions du technicien
        List<Remote.MaintenanceRequest> all = allRequestsOrFail();
        List<Remote.MaintenanceRequest> completed = all.stream()
                .filter(r -> "COMPLETED".equals(r.status()) && r.activeFor(technicianId)).toList();
        int active = WorkloadCalculator.activeFor(technicianId, all).size();

        Double avgHours = completed.stream()
                .filter(r -> r.completedAt() != null && r.assignedAtFor(technicianId) != null)
                .mapToDouble(r -> Duration.between(r.assignedAtFor(technicianId), r.completedAt()).toMinutes() / 60.0)
                .average().stream().boxed().map(TechnicianInsightService::round).findFirst().orElse(null);
        BigDecimal labor = completed.stream().map(Remote.MaintenanceRequest::laborCost).filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        // 2) Leak Detection : eau économisée grâce aux fuites réparées
        double saved = 0;
        int critical = 0;
        boolean leakDown = false;
        for (Remote.MaintenanceRequest r : completed) {
            if (r.leakDetectionId() == null || leakDown) {
                if (r.estimatedLossM3Day() != null) saved += r.estimatedLossM3Day();
                continue;
            }
            try {
                Remote.Leak leak = leaks.findById(r.leakDetectionId());
                if (leak != null && leak.estimatedLossM3Day() != null) saved += leak.estimatedLossM3Day();
                if (leak != null && "CRITICAL".equals(leak.riskLevel())) critical++;
            } catch (FeignException.NotFound e) {
                if (r.estimatedLossM3Day() != null) saved += r.estimatedLossM3Day();
            } catch (FeignException e) {
                leakDown = true;
                degraded.add("service-detection-fuites");
                if (r.estimatedLossM3Day() != null) saved += r.estimatedLossM3Day();
            }
        }

        // 3) Building (GraphQL) : noms des bâtiments servis
        List<String> served = new ArrayList<>();
        Set<Long> buildingIds = new LinkedHashSet<>();
        completed.stream().map(Remote.MaintenanceRequest::buildingId).filter(Objects::nonNull).forEach(buildingIds::add);
        boolean buildingDown = false;
        for (Long id : buildingIds.stream().limit(20).toList()) {
            if (buildingDown) { served.add("Bâtiment #" + id); continue; }
            try {
                served.add(buildings.findById(id).map(b -> b.name() + " (" + b.city() + ")").orElse("Bâtiment #" + id));
            } catch (FeignException e) {
                buildingDown = true;
                degraded.add("service-batiments");
                served.add("Bâtiment #" + id);
            }
        }

        String badge;
        if (completed.size() >= 20 && critical >= 3) badge = "EXPERT";
        else if (completed.size() >= 10) badge = "CONFIRMÉ";
        else if (completed.size() >= 3) badge = "OPÉRATIONNEL";
        else badge = "DÉBUTANT";

        return new Insights.PerformanceReport(technicianId, fullName(technician), technician.getTechnicianProfile().getSpeciality(),
                completed.size(), active, avgHours, labor, round(saved), round(saved * 365), critical, served, badge, degraded);
    }

    // ------------------------------------------------------------------
    private User technician(Long id) {
        User u = users.findById(id).orElseThrow(() -> ApiException.notFound("Utilisateur"));
        if (u.getRole().getName() != RoleName.TECHNICIAN || u.getTechnicianProfile() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "L'utilisateur n'a pas le rôle TECHNICIAN");
        }
        return u;
    }

    private List<Remote.MaintenanceRequest> allRequestsOrFail() {
        try {
            List<Remote.MaintenanceRequest> list = maintenance.findAll();
            return list == null ? List.of() : list;
        } catch (FeignException e) {
            log.warn("Maintenance indisponible : {}", e.getMessage());
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Service Interventions indisponible, réessayez plus tard");
        }
    }

    static int riskRank(String risk) {
        if (risk == null) return 0;
        return switch (risk) {
            case "CRITICAL" -> 4;
            case "HIGH" -> 3;
            case "MEDIUM" -> 2;
            case "LOW" -> 1;
            default -> 0;
        };
    }

    private static boolean matches(String value, String expected) {
        if (value == null || expected == null) return false;
        String v = strip(value), e = strip(expected);
        return v.contains(e) || e.contains(v);
    }

    private static String strip(String s) {
        return java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).trim();
    }

    private static String fullName(User u) { return u.getFirstName() + " " + u.getLastName(); }

    private static double round(double v) { return Math.round(v * 100.0) / 100.0; }
}
