package com.aquasentinel.servicedetectionfuites.service;

import com.aquasentinel.servicedetectionfuites.client.BuildingClient;
import com.aquasentinel.servicedetectionfuites.client.MaintenanceClient;
import com.aquasentinel.servicedetectionfuites.model.DetectionStatus;
import com.aquasentinel.servicedetectionfuites.model.LeakDetection;
import com.aquasentinel.servicedetectionfuites.repository.LeakDetectionRepository;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class DiagnosticService {

    private static final String QUERY = "{ buildings { id name type status city occupantsCount } }";

    private final DriftService driftService;
    private final BuildingClient buildingClient;
    private final MaintenanceClient maintenanceClient;
    private final LeakDetectionRepository leakRepo;

    public Result diagnose(Long buildingId) {
        Map<String, String> sources = new LinkedHashMap<>();

        // 1. Water (via l'analyse de dérive)
        DriftService.Result drift = driftService.analyze(buildingId, 7);
        boolean waterDown = "WATER_INDISPONIBLE".equals(drift.verdict());
        sources.put("water", waterDown ? "INDISPONIBLE" : "OK");

        // 2. Building
        BuildingClient.BuildingDto building = null;
        try {
            var resp = buildingClient.query(Map.of("query", QUERY));
            if (resp != null && resp.data() != null && resp.data().buildings() != null) {
                building = resp.data().buildings().stream()
                        .filter(b -> String.valueOf(buildingId).equals(b.id()))
                        .findFirst().orElse(null);
                sources.put("building", building == null ? "INTROUVABLE" : "OK");
            } else {
                sources.put("building", "INDISPONIBLE");
            }
        } catch (Exception e) {
            log.warn("Appel à service-batiments impossible", e);
            sources.put("building", "INDISPONIBLE");
        }

        // 3. Fuites ouvertes (ta base MongoDB)
        List<LeakDetection> open = leakRepo.findByBuildingId(buildingId).stream()
                .filter(l -> l.getStatus() == DetectionStatus.NEW
                        || l.getStatus() == DetectionStatus.VERIFIED).toList();
        double lossM3Day = open.stream()
                .mapToDouble(l -> l.getEstimatedLossM3Day() == null ? 0 : l.getEstimatedLossM3Day()).sum();
        Double baseline = building == null ? null : PriorityService.estimateBaseline(building);
        Double lossPct = (baseline == null || open.isEmpty()) ? null : lossM3Day / baseline * 100;

        // 4. Maintenance
        List<MaintenanceClient.Request> active = List.of();
        boolean maintenanceDown = false;
        try {
            active = maintenanceClient.findAll().stream()
                    .filter(r -> buildingId.equals(r.buildingId()))
                    .filter(r -> !"COMPLETED".equals(r.status()) && !"CANCELLED".equals(r.status()))
                    .toList();
            sources.put("maintenance", "OK");
        } catch (Exception e) {
            log.warn("Appel à service-interventions impossible", e);
            maintenanceDown = true;
            sources.put("maintenance", "INDISPONIBLE");
        }

        // 5. Règles métier
        LocalDateTime now = LocalDateTime.now();
        long overdue = open.stream().filter(l -> l.getDetectedAt() != null
                && Duration.between(l.getDetectedAt(), now).toMinutes() / 60.0
                   > SlaPolicy.maxHours(l.getRiskLevel())).count();

        String verdict;
        String reco;
        if (!open.isEmpty()) {
            if (maintenanceDown) {
                verdict = "A_VERIFIER_MAINTENANCE_INDISPONIBLE";
                reco = "Réessayer : impossible de savoir si une intervention existe";
            } else if (active.isEmpty()) {
                verdict = "INTERVENTION_A_PLANIFIER";
                reco = "Créer une intervention : fuite ouverte sans prise en charge";
            } else if (overdue > 0) {
                verdict = "INTERVENTION_EN_RETARD";
                reco = "Relancer le technicien et prévenir le gestionnaire";
            } else {
                verdict = "DEJA_PRISE_EN_CHARGE";
                reco = "Suivre l'intervention en cours";
            }
        } else if ("DERIVE_SUSPECTE".equals(drift.verdict())) {
            verdict = "CREER_ALERTE";
            reco = "Dérive de consommation sans alerte ouverte : vérifier le bâtiment";
        } else if (waterDown) {
            verdict = "DONNEES_INDISPONIBLES";
            reco = "Réessayer plus tard";
        } else {
            verdict = "SURVEILLER";
            reco = "Aucune action nécessaire";
        }

        return new Result(buildingId, building == null ? null : building.name(), verdict, reco,
                open.size(), lossM3Day, lossPct, drift.verdict(), drift.variationPct(),
                active.size(), overdue, sources);
    }

    @Schema(name = "DiagnosticResult", description = "Diagnostic d'un bâtiment")
    public record Result(Long buildingId, String buildingName, String verdict, String recommendation,
                         int openLeaks, double lossM3Day, Double lossPctOfBaseline,
                         String driftVerdict, Double driftVariationPct,
                         int activeInterventions, long overdueLeaks, Map<String, String> sources) {}
}
