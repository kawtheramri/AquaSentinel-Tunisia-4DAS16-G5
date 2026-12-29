package com.aquasentinel.servicedetectionfuites.service;

import com.aquasentinel.servicedetectionfuites.client.WaterClient;
import com.aquasentinel.servicedetectionfuites.exception.ConflictException;
import com.aquasentinel.servicedetectionfuites.model.DetectionStatus;
import com.aquasentinel.servicedetectionfuites.model.LeakDetection;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Comparator;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class CrossCheckService {

    private static final double TOLERANCE = 1.10;  // +10 % accepté
    private static final long MIN_HOURS = 24;      // un cycle jour/nuit

    private final LeakDetectionService leakService;
    private final WaterClient waterClient;

    public Result check(String leakId) {
        LeakDetection leak = leakService.findById(leakId);
        if (leak.getStatus() != DetectionStatus.NEW
                && leak.getStatus() != DetectionStatus.VERIFIED) {
            throw new ConflictException("Seule une alerte ouverte peut être contre-vérifiée");
        }
        Double expected = leak.getExpectedValue();

        List<WaterClient.Measurement> after;
        try {
            after = waterClient.findByBuilding(leak.getBuildingId()).stream()
                    .filter(m -> !"INVALID".equals(m.status()))
                    .filter(m -> m.measuredAt().isAfter(leak.getDetectedAt()))
                    .sorted(Comparator.comparing(WaterClient.Measurement::measuredAt))
                    .toList();
        } catch (Exception e) {
            log.warn("Appel à service-consommation impossible", e);
            return new Result(leakId, "WATER_INDISPONIBLE", null, expected, 0);
        }

        Result insufficient = new Result(leakId, "DONNEES_INSUFFISANTES",
                null, expected, after.size());
        if (after.size() < 2 || expected == null || expected <= 0) {
            return insufficient;
        }

        long hours = Duration.between(after.get(0).measuredAt(),
                after.get(after.size() - 1).measuredAt()).toHours();
        if (hours < MIN_HOURS) {
            return insufficient;
        }

        // le 1er relevé couvre la période précédente : on l'ignore
        double total = after.stream().skip(1)
                .filter(m -> m.consumptionM3() != null)
                .mapToDouble(m -> m.consumptionM3().doubleValue())
                .sum();
        double daily = total * 24 / hours;

        String verdict = daily <= expected * TOLERANCE
                ? "FAUSSE_ALERTE_PROBABLE" : "FUITE_PERSISTANTE";
        return new Result(leakId, verdict, daily, expected, after.size());
    }

    @Schema(name = "CrossCheckResult", description = "Résultat de la contre-vérification")
    public record Result(String leakId, String verdict, Double dailyM3,
                         Double expectedM3, int measurementsUsed) {}
}
