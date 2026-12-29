package com.aquasentinel.servicedetectionfuites.service;

import com.aquasentinel.servicedetectionfuites.client.WaterClient;
import com.aquasentinel.servicedetectionfuites.model.DetectionStatus;
import com.aquasentinel.servicedetectionfuites.repository.LeakDetectionRepository;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class DriftService {

    private static final double DRIFT_THRESHOLD_PCT = 30.0;
    private static final int MIN_READINGS = 2;

    private final WaterClient waterClient;
    private final LeakDetectionRepository leakRepo;

    public Result analyze(Long buildingId, int days) {
        List<WaterClient.Measurement> valid;
        try {
            valid = waterClient.findByBuilding(buildingId).stream()
                    .filter(m -> !"INVALID".equals(m.status()))
                    .filter(m -> m.consumptionM3() != null && m.measuredAt() != null)
                    .toList();
        } catch (Exception e) {
            log.warn("Appel à service-consommation impossible", e);
            return new Result(buildingId, "WATER_INDISPONIBLE", null, null, null, false, "REESSAYER_PLUS_TARD");
        }

        boolean openLeak = leakRepo.findByBuildingId(buildingId).stream()
                .anyMatch(l -> l.getStatus() == DetectionStatus.NEW
                        || l.getStatus() == DetectionStatus.VERIFIED);

        if (valid.isEmpty()) {
            return new Result(buildingId, "DONNEES_INSUFFISANTES", null, null, null, openLeak, "AUCUNE");
        }

        // date de référence = dernier relevé connu
        LocalDateTime ref = valid.stream().map(WaterClient.Measurement::measuredAt)
                .max(LocalDateTime::compareTo).get();
        LocalDateTime midLimit = ref.minusDays(days);
        LocalDateTime startLimit = ref.minusDays(2L * days);

        List<WaterClient.Measurement> recent = valid.stream()
                .filter(m -> m.measuredAt().isAfter(midLimit) && !m.measuredAt().isAfter(ref))
                .toList();
        List<WaterClient.Measurement> previous = valid.stream()
                .filter(m -> m.measuredAt().isAfter(startLimit) && !m.measuredAt().isAfter(midLimit))
                .toList();

        if (recent.size() < MIN_READINGS || previous.size() < MIN_READINGS) {
            return new Result(buildingId, "DONNEES_INSUFFISANTES", null, null, null, openLeak, "AUCUNE");
        }

        double recentDaily = recent.stream().mapToDouble(m -> m.consumptionM3().doubleValue()).sum() / days;
        double previousDaily = previous.stream().mapToDouble(m -> m.consumptionM3().doubleValue()).sum() / days;

        if (previousDaily <= 0) {
            return new Result(buildingId, "DONNEES_INSUFFISANTES", recentDaily, previousDaily, null, openLeak, "AUCUNE");
        }

        double variation = (recentDaily - previousDaily) / previousDaily * 100;
        if (variation < DRIFT_THRESHOLD_PCT) {
            return new Result(buildingId, "STABLE", recentDaily, previousDaily, variation, openLeak, "AUCUNE");
        }
        String reco = openLeak ? "ALERTE_DEJA_OUVERTE" : "CREER_ALERTE";
        return new Result(buildingId, "DERIVE_SUSPECTE", recentDaily, previousDaily, variation, openLeak, reco);
    }

    @Schema(name = "DriftResult", description = "Analyse de dérive")
    public record Result(Long buildingId, String verdict, Double recentDailyM3,
                         Double previousDailyM3, Double variationPct,
                         boolean openLeak, String recommendation) {}
}
