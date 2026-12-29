package com.aquasentinel.serviceconsommation.service;

import com.aquasentinel.serviceconsommation.client.LeakClient;
import io.swagger.v3.oas.annotations.media.Schema;
import com.aquasentinel.serviceconsommation.client.LeakClient.LeakDto;
import com.aquasentinel.serviceconsommation.entity.ConsumptionSummary;
import com.aquasentinel.serviceconsommation.entity.LeakLoss;
import com.aquasentinel.serviceconsommation.entity.WaterMeasurement;
import com.aquasentinel.serviceconsommation.exception.ServiceUnavailableException;
import com.aquasentinel.serviceconsommation.repository.LeakLossRepository;
import com.aquasentinel.serviceconsommation.repository.WaterMeasurementRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

// S2 : quelle part de la consommation d'un bilan est due aux fuites ?
// fuites ouvertes : lues dans Leak Detection, fuites reparees : table leak_loss (remplie par A3)
@Slf4j
@Service
@RequiredArgsConstructor
public class LeakShareService {

    private final ConsumptionSummaryService summaryService;
    private final LeakClient leakClient;
    private final LeakLossRepository leakLossRepo;
    private final WaterMeasurementRepository measurementRepo;

    @Schema(name = "PartDesFuites")
    public record Result(Long summaryId, Long buildingId, LocalDate periodStart, LocalDate periodEnd,
                         BigDecimal totalM3, BigDecimal leakM3, BigDecimal netM3, BigDecimal leakPct,
                         int openLeaks, int repairedLeaks) {}

    public Result leakShare(Long summaryId) {
        ConsumptionSummary summary = summaryService.findById(summaryId);
        LocalDateTime start = summary.getPeriodStart().atStartOfDay();
        LocalDateTime end = lastReading(summary, start);

        List<LeakDto> leaks;
        try {
            leaks = leakClient.findByBuilding(summary.getBuildingId());
        } catch (Exception e) {
            log.warn("[S2] Leak Detection indisponible : {}", e.getMessage());
            throw new ServiceUnavailableException("Leak Detection Service indisponible. Réessayez plus tard.");
        }

        double lost = 0;
        int open = 0;
        for (LeakDto leak : leaks) {
            boolean isOpen = "NEW".equals(leak.status()) || "VERIFIED".equals(leak.status());
            if (!isOpen || leak.detectedAt() == null || leak.estimatedLossM3Day() == null) {
                continue;
            }
            double days = daysInPeriod(leak.detectedAt(), end, start, end);
            if (days > 0) {
                lost += leak.estimatedLossM3Day() * days;
                open++;
            }
        }

        int repaired = 0;
        for (LeakLoss loss : leakLossRepo.findByBuildingId(summary.getBuildingId())) {
            double days = daysInPeriod(loss.getStartedAt(), loss.getResolvedAt(), start, end);
            if (days > 0) {
                lost += loss.getLossM3Day() * days;
                repaired++;
            }
        }

        BigDecimal total = summary.getTotalM3() == null ? BigDecimal.ZERO : summary.getTotalM3();
        // la perte est une estimation : elle ne peut pas depasser le total mesure
        BigDecimal leakM3 = BigDecimal.valueOf(lost).setScale(3, RoundingMode.HALF_UP).min(total);
        BigDecimal pct = total.signum() == 0 ? BigDecimal.ZERO
                : leakM3.multiply(BigDecimal.valueOf(100)).divide(total, 2, RoundingMode.HALF_UP);
        return new Result(summaryId, summary.getBuildingId(), summary.getPeriodStart(), summary.getPeriodEnd(),
                total, leakM3, total.subtract(leakM3), pct, open, repaired);
    }

    // apres le dernier releve, l'eau perdue n'est pas encore dans le total du bilan
    private LocalDateTime lastReading(ConsumptionSummary summary, LocalDateTime start) {
        LocalDateTime last = start;
        for (WaterMeasurement m : measurementRepo.findByBuildingIdAndMeasuredAtBetween(
                summary.getBuildingId(), start, summary.getPeriodEnd().atTime(LocalTime.MAX))) {
            if (m.getConsumptionM3() != null && m.getMeasuredAt().isAfter(last)) {
                last = m.getMeasuredAt();
            }
        }
        return last;
    }

    // nombre de jours de la fuite qui tombent dans la periode du bilan
    private double daysInPeriod(LocalDateTime leakStart, LocalDateTime leakEnd, LocalDateTime start, LocalDateTime end) {
        LocalDateTime from = leakStart.isAfter(start) ? leakStart : start;
        LocalDateTime to = leakEnd.isBefore(end) ? leakEnd : end;
        return from.isBefore(to) ? Duration.between(from, to).toMinutes() / 1440.0 : 0;
    }
}
