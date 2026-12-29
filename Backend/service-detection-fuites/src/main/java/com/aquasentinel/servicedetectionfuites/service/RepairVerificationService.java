package com.aquasentinel.servicedetectionfuites.service;

import com.aquasentinel.servicedetectionfuites.messaging.Events;
import com.aquasentinel.servicedetectionfuites.messaging.LeakEventPublisher;
import com.aquasentinel.servicedetectionfuites.model.*;
import com.aquasentinel.servicedetectionfuites.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Comparator;

@Slf4j
@Service
@RequiredArgsConstructor
public class RepairVerificationService {

    private static final int REQUIRED_READINGS = 2;     // relevés nécessaires pour conclure
    private static final double TOLERANCE_PCT = 10.0;   // écart toléré par rapport à la normale

    private final ProcessedEventRepository processedRepo;
    private final LeakDetectionRepository leakRepo;
    private final LeakStatusHistoryRepository historyRepo;
    private final RepairWatchRepository watchRepo;
    private final BuildingFlowProfileRepository profileRepo;
    private final LeakConfirmationService confirmationService;
    private final LeakEventPublisher publisher;

    /** A3, étape 1 : une intervention est déclarée terminée -> on lance la surveillance. */
    public String onInterventionCompleted(Events.InterventionCompletedEvent e) {
        String eventId = e.eventId() != null ? e.eventId() : "intervention.completed:" + e.interventionId();
        if (processedRepo.existsById(eventId)) return "DOUBLON_IGNORE";
        processedRepo.save(ProcessedEvent.builder()
                .eventId(eventId).eventType("intervention.completed").processedAt(LocalDateTime.now()).build());

        LeakDetection leak = null;
        if (e.leakDetectionId() != null) {
            leak = leakRepo.findById(e.leakDetectionId()).orElse(null);
        }
        if (leak == null && e.buildingId() != null) {
            leak = leakRepo.findByBuildingId(e.buildingId()).stream()
                    .filter(this::isOpen)
                    .max(Comparator.comparing(LeakDetection::getDetectedAt,
                            Comparator.nullsFirst(Comparator.naturalOrder())))
                    .orElse(null);
        }
        if (leak == null) return "AUCUNE_FUITE_OUVERTE";
        if (!isOpen(leak)) return "FUITE_DEJA_CLOTUREE";
        if (watchRepo.findFirstByBuildingIdAndStatus(leak.getBuildingId(), RepairWatch.ACTIVE).isPresent()) {
            return "SURVEILLANCE_DEJA_EN_COURS";
        }

        double fallback = leak.getExpectedValue() == null ? 0.0 : leak.getExpectedValue();
        double baseline = profileRepo.findById(leak.getBuildingId())
                .map(BuildingFlowProfile::getAvgDailyM3)
                .filter(v -> v > 0)
                .orElse(fallback);

        watchRepo.save(RepairWatch.builder()
                .buildingId(leak.getBuildingId())
                .leakId(leak.getId())
                .interventionId(e.interventionId())
                .startedAt(LocalDateTime.now())
                .baselineDailyM3(baseline)
                .status(RepairWatch.ACTIVE)
                .build());
        history(leak, leak.getStatus(), "Intervention " + e.interventionId()
                + " déclarée terminée : surveillance post-réparation (A3)");
        return "SURVEILLANCE_DEMARREE (référence " + r2(baseline) + " m3/j)";
    }

    /** A3, étape 2 : chaque relevé reçu pendant la surveillance (appelé par A1). */
    public String onMeasurement(RepairWatch w, double daily) {
        LeakDetection leak = leakRepo.findById(w.getLeakId()).orElse(null);
        if (leak == null) {
            close(w, RepairWatch.FAILED);
            return "SURVEILLANCE_ANNULEE_FUITE_INTROUVABLE";
        }

        double base = w.getBaselineDailyM3();
        boolean normal = base > 0 ? daily <= base * (1 + TOLERANCE_PCT / 100) : daily <= 0.001;
        if (normal) w.setNormalReadings(w.getNormalReadings() + 1);
        else w.setAbnormalReadings(w.getAbnormalReadings() + 1);

        if (w.getNormalReadings() >= REQUIRED_READINGS) {
            DetectionStatus old = leak.getStatus();
            leak.resolve();
            leakRepo.save(leak);
            history(leak, old, "Réparation validée : " + REQUIRED_READINGS + " relevés revenus à la normale (A3)");
            close(w, RepairWatch.VALIDATED);
            double days = leak.getDetectedAt() == null ? 0
                    : Duration.between(leak.getDetectedAt(), LocalDateTime.now()).toHours() / 24.0;
            publisher.publishResolved(leak, w.getInterventionId(), days);
            return "REPARATION_VALIDEE";
        }

        if (w.getAbnormalReadings() >= REQUIRED_READINGS) {
            RiskLevel before = leak.getRiskLevel();
            leak.setRiskLevel(escalate(before));
            leak.setMeasuredValue(r2(daily));
            leak.setEstimatedLossM3Day(r2(Math.max(0, daily - base)));
            leakRepo.save(leak);
            history(leak, leak.getStatus(), "Réparation inefficace : anomalie persistante, risque "
                    + before + " -> " + leak.getRiskLevel() + " (A3)");
            close(w, RepairWatch.FAILED);
            confirmationService.confirm(leak, LeakEventPublisher.REPAIR_FAILED);
            return "REPARATION_INEFFICACE";
        }

        watchRepo.save(w);
        return "SURVEILLANCE (" + w.getNormalReadings() + " normal / " + w.getAbnormalReadings() + " anormal)";
    }

    private void close(RepairWatch w, String status) {
        w.setStatus(status);
        w.setClosedAt(LocalDateTime.now());
        watchRepo.save(w);
    }

    private void history(LeakDetection l, DetectionStatus old, String reason) {
        historyRepo.save(LeakStatusHistory.builder()
                .leakDetectionId(l.getId())
                .oldStatus(old)
                .newStatus(l.getStatus())
                .changedAt(LocalDateTime.now())
                .reason(reason)
                .build());
    }

    private boolean isOpen(LeakDetection l) {
        return l.getStatus() == DetectionStatus.NEW || l.getStatus() == DetectionStatus.VERIFIED;
    }

    private static RiskLevel escalate(RiskLevel r) {
        if (r == null) return RiskLevel.MEDIUM;
        return switch (r) {
            case LOW -> RiskLevel.MEDIUM;
            case MEDIUM -> RiskLevel.HIGH;
            case HIGH, CRITICAL -> RiskLevel.CRITICAL;
        };
    }

    private static double r2(double v) {
        return Math.round(v * 100) / 100.0;
    }
}
