package com.aquasentinel.servicefacturation.service;

import com.aquasentinel.servicefacturation.entity.LeakHold;
import com.aquasentinel.servicefacturation.entity.SavingsEstimate;
import com.aquasentinel.servicefacturation.entity.WaterInvoice;
import com.aquasentinel.servicefacturation.enums.EstimateType;
import com.aquasentinel.servicefacturation.enums.InvoiceStatus;
import com.aquasentinel.servicefacturation.messaging.LeakConfirmedEvent;
import com.aquasentinel.servicefacturation.messaging.LeakResolvedEvent;
import com.aquasentinel.servicefacturation.repository.LeakHoldRepository;
import com.aquasentinel.servicefacturation.repository.WaterInvoiceRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Comparator;

@Service
public class LeakEventService {

    private static final Logger log = LoggerFactory.getLogger(LeakEventService.class);

    private final LeakHoldRepository holds;
    private final WaterInvoiceRepository invoices;
    private final TariffCalculator calculator;

    public LeakEventService(LeakHoldRepository holds, WaterInvoiceRepository invoices,
                            TariffCalculator calculator) {
        this.holds = holds;
        this.invoices = invoices;
        this.calculator = calculator;
    }

    /** A2 : fuite confirmée, les brouillons concernés deviennent provisoires. */
    @Transactional
    public void confirmed(LeakConfirmedEvent event) {
        if (holds.findByLeakId(event.leakId()).isPresent()) {
            return; // message déjà traité
        }
        LeakHold hold = newHold(event.leakId(), event.buildingId());
        hold.setConfirmedAt(event.occurredAt());
        holds.save(hold);

        invoices.findByBuildingId(event.buildingId()).stream()
                .filter(i -> i.getStatus() == InvoiceStatus.DRAFT)
                .filter(i -> !i.getPeriodEnd().isBefore(event.occurredAt().toLocalDate()))
                .forEach(i -> {
                    i.setStatus(InvoiceStatus.PROVISIONAL);
                    log.info("[A2] facture {} passée en PROVISIONAL", i.getId());
                });
    }

    /** A1 : fuite résolue, on débloque les factures et on estime l'économie mensuelle. */
    @Transactional
    public void resolved(LeakResolvedEvent event) {
        LeakHold hold = holds.findByLeakId(event.leakId())
                .orElseGet(() -> newHold(event.leakId(), event.buildingId()));
        if (hold.getResolvedAt() != null) {
            return; // message déjà traité
        }
        hold.setResolvedAt(event.occurredAt() == null ? LocalDateTime.now() : event.occurredAt());
        holds.saveAndFlush(hold);

        if (!holds.existsByBuildingIdAndResolvedAtIsNull(event.buildingId())) {
            invoices.findByBuildingId(event.buildingId()).stream()
                    .filter(i -> i.getStatus() == InvoiceStatus.PROVISIONAL)
                    .forEach(i -> i.setStatus(InvoiceStatus.DRAFT));
        }

        WaterInvoice latest = invoices.findByBuildingId(event.buildingId()).stream()
                .filter(i -> i.getStatus() != InvoiceStatus.CANCELLED)
                .max(Comparator.comparing(WaterInvoice::getPeriodEnd).thenComparing(WaterInvoice::getId))
                .orElse(null);
        if (latest == null || event.waterSavedM3PerMonth() == null) {
            log.warn("[A1] aucune économie calculable pour le bâtiment {}", event.buildingId());
            return;
        }

        // Valorisation au tarif réel du bâtiment (tranches), pas à un prix moyen
        double consumption = latest.getConsumptionM3();
        double saved = Math.min(event.waterSavedM3PerMonth(), consumption);
        BigDecimal amount = calculator.cost(latest.getTariffPlan(), consumption)
                .subtract(calculator.cost(latest.getTariffPlan(), consumption - saved));

        SavingsEstimate estimate = new SavingsEstimate();
        estimate.setInvoice(latest);
        estimate.setType(EstimateType.FORECAST);
        estimate.setMaintenanceRequestId(event.interventionId());
        estimate.setLeakDetectionId(event.leakId());
        estimate.setSavedM3(saved);
        estimate.setSavedAmount(amount);
        latest.getSavingsEstimates().add(estimate);
        log.info("[A1] économie prévue : {} m3, {} TND (facture {})", saved, amount, latest.getId());
    }

    private LeakHold newHold(String leakId, Long buildingId) {
        LeakHold hold = new LeakHold();
        hold.setLeakId(leakId);
        hold.setBuildingId(buildingId);
        return hold;
    }
}
