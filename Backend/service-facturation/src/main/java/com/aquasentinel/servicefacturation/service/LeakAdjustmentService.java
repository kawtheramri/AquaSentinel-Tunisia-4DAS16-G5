package com.aquasentinel.servicefacturation.service;

import com.aquasentinel.servicefacturation.client.MaintenanceClient;
import com.aquasentinel.servicefacturation.client.MaintenanceRequestDTO;
import com.aquasentinel.servicefacturation.dto.LeakAdjustmentDTO;
import com.aquasentinel.servicefacturation.entity.SavingsEstimate;
import com.aquasentinel.servicefacturation.entity.WaterInvoice;
import com.aquasentinel.servicefacturation.enums.InvoiceStatus;
import com.aquasentinel.servicefacturation.exception.ResourceNotFoundException;
import com.aquasentinel.servicefacturation.repository.WaterInvoiceRepository;
import feign.FeignException;
import org.springframework.cloud.client.circuitbreaker.NoFallbackAvailableException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * M2 : dégrèvement après réparation d'une fuite
 *  - Interventions : preuve de la réparation, date de fin et débit perdu
 *  - Consommation : volume réel de la période (corrections comprises)
 */
@Service
public class LeakAdjustmentService {

    private final MaintenanceClient maintenanceClient;
    private final ConsumptionService consumptionService;
    private final WaterInvoiceRepository invoiceRepository;
    private final TariffCalculator calculator;

    public LeakAdjustmentService(MaintenanceClient maintenanceClient,
                                 ConsumptionService consumptionService,
                                 WaterInvoiceRepository invoiceRepository,
                                 TariffCalculator calculator) {
        this.maintenanceClient = maintenanceClient;
        this.consumptionService = consumptionService;
        this.invoiceRepository = invoiceRepository;
        this.calculator = calculator;
    }

    @Transactional
    public LeakAdjustmentDTO adjust(Long invoiceId, Long maintenanceRequestId) {
        WaterInvoice invoice = invoiceRepository.findById(invoiceId)
                .orElseThrow(() -> new ResourceNotFoundException("Facture introuvable : " + invoiceId));
        if (invoice.getStatus() != InvoiceStatus.DRAFT && invoice.getStatus() != InvoiceStatus.PROVISIONAL) {
            throw new IllegalArgumentException("Seule une facture DRAFT ou PROVISIONAL peut être dégrevée");
        }
        if (invoice.getSavingsEstimates().stream()
                .anyMatch(e -> e.getType() != com.aquasentinel.servicefacturation.enums.EstimateType.FORECAST)) {
            throw new IllegalArgumentException("Cette facture a déjà été dégrevée");
        }

        MaintenanceRequestDTO repair = findRepair(maintenanceRequestId);
        if (!invoice.getBuildingId().equals(repair.buildingId())) {
            throw new IllegalArgumentException("L'intervention concerne un autre bâtiment");
        }
        if (!"COMPLETED".equals(repair.status()) || repair.completedAt() == null) {
            throw new IllegalArgumentException("La réparation n'est pas terminée");
        }
        if (repair.estimatedLossM3Day() == null || repair.estimatedLossM3Day() <= 0) {
            throw new IllegalArgumentException("Débit de fuite non renseigné sur l'intervention");
        }
        LocalDate repairedOn = repair.completedAt().toLocalDate();
        if (repairedOn.isBefore(invoice.getPeriodStart())) {
            throw new IllegalArgumentException("La fuite a été réparée avant la période facturée");
        }

        double measured = consumptionService
                .summarize(invoice.getBuildingId(), invoice.getPeriodStart(), invoice.getPeriodEnd())
                .totalConsumptionM3().doubleValue();
        LocalDate leakEnd = repairedOn.isAfter(invoice.getPeriodEnd()) ? invoice.getPeriodEnd() : repairedOn;
        long leakDays = ChronoUnit.DAYS.between(invoice.getPeriodStart(), leakEnd) + 1;

        // On retire le volume perdu, sans jamais descendre sous le quota
        double excess = Math.max(0, measured - invoice.getQuotaM3());
        double removed = Math.min(repair.estimatedLossM3Day() * leakDays, excess);
        if (removed <= 0) {
            throw new IllegalArgumentException("Aucune surconsommation à dégrever");
        }

        BigDecimal previousTotal = invoice.getTotalAmount();
        double billed = measured - removed;
        calculator.apply(invoice, invoice.getTariffPlan(), billed, invoice.getQuotaM3());
        BigDecimal saved = previousTotal.subtract(invoice.getTotalAmount());

        SavingsEstimate estimate = new SavingsEstimate();
        estimate.setInvoice(invoice);
        estimate.setType(com.aquasentinel.servicefacturation.enums.EstimateType.DEGREVEMENT);
        estimate.setMaintenanceRequestId(maintenanceRequestId);
        estimate.setLeakDetectionId(repair.leakDetectionId());
        estimate.setSavedM3(removed);
        estimate.setSavedAmount(saved);
        invoice.getSavingsEstimates().add(estimate);
        invoiceRepository.save(invoice);

        return new LeakAdjustmentDTO(invoiceId, maintenanceRequestId, leakDays, measured,
                invoice.getQuotaM3(), removed, billed, previousTotal, invoice.getTotalAmount(), saved);
    }

    private MaintenanceRequestDTO findRepair(Long id) {
        try {
            return maintenanceClient.getById(id);
        } catch (NoFallbackAvailableException e) {
            if (e.getCause() instanceof FeignException.NotFound) {
                throw new ResourceNotFoundException("Intervention introuvable : " + id);
            }
            throw e;
        }
    }
}
