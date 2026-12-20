package com.aquasentinel.servicedetectionfuites.service;

import com.aquasentinel.servicedetectionfuites.messaging.Events;
import com.aquasentinel.servicedetectionfuites.messaging.LeakEventPublisher;
import com.aquasentinel.servicedetectionfuites.model.*;
import com.aquasentinel.servicedetectionfuites.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class RealTimeDetectionService {

    private static final int LEARNING_SAMPLES = 3;            // relevés pour apprendre la normale
    private static final double DEVIATION_PCT = 30.0;         // seuil de pic
    private static final int PERSISTENCE = 2;                 // pics d'affilée pour déclarer une fuite
    private static final int NIGHT_START_HOUR = 1;
    private static final int NIGHT_END_HOUR = 6;
    private static final double NIGHT_FLOW_M3_PER_HOUR = 0.02; // 20 L/h la nuit = anormal
    private static final double ALPHA = 0.2;                  // poids d'un nouveau relevé dans la moyenne

    private final ProcessedEventRepository processedRepo;
    private final BuildingFlowProfileRepository profileRepo;
    private final LeakDetectionRepository leakRepo;
    private final LeakStatusHistoryRepository historyRepo;
    private final RepairWatchRepository watchRepo;
    private final RepairVerificationService repairService;
    private final LeakConfirmationService confirmationService;
    private final LeakEventPublisher publisher;

    public String handle(Events.MeasurementRecordedEvent e) {
        if (e.buildingId() == null || e.consumptionM3() == null || e.measuredAt() == null) {
            return "IGNORE_MESSAGE_INCOMPLET";
        }
        String eventId = e.eventId() != null ? e.eventId() : "measurement.recorded:" + e.measurementId();
        if (processedRepo.existsById(eventId)) return "DOUBLON_IGNORE";

        String result = process(e);
        processedRepo.save(ProcessedEvent.builder()
                .eventId(eventId).eventType("measurement.recorded").processedAt(LocalDateTime.now()).build());
        return result;
    }

    private String process(Events.MeasurementRecordedEvent e) {
        Long b = e.buildingId();
        double hours = (e.periodHours() == null || e.periodHours() <= 0) ? 24 : e.periodHours();
        double daily = e.consumptionM3() * 24 / hours;

        // Si une réparation est en cours de vérification, le relevé sert à A3
        Optional<RepairWatch> watch = watchRepo.findFirstByBuildingIdAndStatus(b, RepairWatch.ACTIVE);
        if (watch.isPresent()) return repairService.onMeasurement(watch.get(), daily);

        BuildingFlowProfile p = profileRepo.findById(b)
                .orElseGet(() -> BuildingFlowProfile.builder().buildingId(b).build());
        boolean learned = p.getSamples() >= LEARNING_SAMPLES;
        double avg = p.getAvgDailyM3();
        double flowPerHour = e.consumptionM3() / hours;
        int hour = e.measuredAt().getHour();

        boolean night = hours <= 6 && hour >= NIGHT_START_HOUR && hour < NIGHT_END_HOUR
                && flowPerHour >= NIGHT_FLOW_M3_PER_HOUR;
        boolean spike = learned && avg > 0 && (daily - avg) / avg * 100 >= DEVIATION_PCT;

        // Relevé normal : on apprend (jamais à partir d'un relevé anormal)
        if (!night && !spike) {
            p.setAvgDailyM3(learned ? avg * (1 - ALPHA) + daily * ALPHA
                    : (avg * p.getSamples() + daily) / (p.getSamples() + 1));
            p.setSamples(p.getSamples() + 1);
            p.setConsecutiveAnomalies(0);
            p.setLastMeasuredAt(e.measuredAt());
            profileRepo.save(p);
            return learned ? "NORMAL (référence " + r2(p.getAvgDailyM3()) + " m3/j)"
                    : "APPRENTISSAGE (" + p.getSamples() + "/" + LEARNING_SAMPLES + ")";
        }

        // Relevé anormal
        p.setConsecutiveAnomalies(p.getConsecutiveAnomalies() + 1);
        p.setLastMeasuredAt(e.measuredAt());
        profileRepo.save(p);
        if (!night && p.getConsecutiveAnomalies() < PERSISTENCE) {
            return "ANOMALIE_A_CONFIRMER (" + p.getConsecutiveAnomalies() + "/" + PERSISTENCE + ")";
        }

        String rule = night ? "DEBIT_NOCTURNE" : "PIC_PERSISTANT";
        double expected = learned ? avg : 0.0;
        double measured = night ? expected + flowPerHour * 24 : daily;

        // Anti-doublon métier : une fuite déjà ouverte est mise à jour, pas recréée
        Optional<LeakDetection> open = leakRepo.findByBuildingId(b).stream()
                .filter(this::isOpen)
                .max(Comparator.comparing(LeakDetection::getDetectedAt,
                        Comparator.nullsFirst(Comparator.naturalOrder())));
        if (open.isPresent()) {
            LeakDetection l = open.get();
            double newLoss = Math.max(0, measured - expected);
            double oldLoss = l.getEstimatedLossM3Day() == null ? 0 : l.getEstimatedLossM3Day();
            if (newLoss > oldLoss) {
                l.setMeasuredValue(r2(measured));
                l.setExpectedValue(r2(expected));
                l.setEstimatedLossM3Day(r2(newLoss));
                leakRepo.save(l);
            }
            return "FUITE_DEJA_OUVERTE_MISE_A_JOUR (" + l.getId() + ")";
        }

        LeakDetection l = LeakDetection.builder()
                .buildingId(b)
                .measurementId(e.measurementId() != null ? e.measurementId() : "EVT-" + UUID.randomUUID())
                .detectedAt(e.measuredAt())
                .method(method(night ? "NIGHT_FLOW" : "SUDDEN_PEAK"))
                .measuredValue(r2(measured))
                .expectedValue(r2(expected))
                .build();
        l.analyze();                       // perte estimée + niveau de risque + statut NEW
        l = leakRepo.save(l);
        historyRepo.save(LeakStatusHistory.builder()
                .leakDetectionId(l.getId())
                .newStatus(DetectionStatus.NEW)
                .changedAt(LocalDateTime.now())
                .reason("Détection automatique (A1) : " + rule)
                .build());
        p.setConsecutiveAnomalies(0);
        profileRepo.save(p);

        publisher.publishDetected(l, rule);
        if (l.getRiskLevel() == RiskLevel.CRITICAL) {
            confirmationService.confirm(l, "AUTO_CRITIQUE_" + rule);   // A2 sans attendre un humain
            return "FUITE_CREEE_ET_CONFIRMEE (" + l.getId() + ", CRITICAL)";
        }
        return "FUITE_CREEE (" + l.getId() + ", " + l.getRiskLevel() + ")";
    }

    private boolean isOpen(LeakDetection l) {
        return l.getStatus() == DetectionStatus.NEW || l.getStatus() == DetectionStatus.VERIFIED;
    }

    /** Utilise la valeur de DetectionMethod si elle existe, sinon la première. */
    private static DetectionMethod method(String name) {
        return Arrays.stream(DetectionMethod.values())
                .filter(m -> m.name().equals(name))
                .findFirst()
                .orElse(DetectionMethod.values()[0]);
    }

    private static double r2(double v) {
        return Math.round(v * 100) / 100.0;
    }
}
