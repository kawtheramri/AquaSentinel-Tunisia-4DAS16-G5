package com.aquasentinel.servicefacturation.service;

import com.aquasentinel.servicefacturation.client.ConsumptionClient;
import com.aquasentinel.servicefacturation.client.MeasurementDTO;
import com.aquasentinel.servicefacturation.dto.InvoiceProjectionDTO;
import com.aquasentinel.servicefacturation.entity.WaterInvoice;
import com.aquasentinel.servicefacturation.enums.InvoiceStatus;
import com.aquasentinel.servicefacturation.exception.ResourceNotFoundException;
import com.aquasentinel.servicefacturation.repository.WaterInvoiceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;

/** S1 : projection de la facture de fin de mois à partir des relevés (Consommation). */
@Service
public class InvoiceProjectionService {

    private final ConsumptionClient consumptionClient;
    private final WaterInvoiceRepository invoices;
    private final TariffCalculator calculator;

    public InvoiceProjectionService(ConsumptionClient consumptionClient,
                                    WaterInvoiceRepository invoices,
                                    TariffCalculator calculator) {
        this.consumptionClient = consumptionClient;
        this.invoices = invoices;
        this.calculator = calculator;
    }

    @Transactional(readOnly = true)
    public InvoiceProjectionDTO project(Long buildingId, YearMonth month) {
        // Le tarif et le quota par jour viennent de la dernière facture du bâtiment
        WaterInvoice reference = invoices.findByBuildingId(buildingId).stream()
                .filter(i -> i.getStatus() != InvoiceStatus.CANCELLED)
                .max(Comparator.comparing(WaterInvoice::getPeriodEnd).thenComparing(WaterInvoice::getId))
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Aucune facture de référence pour ce bâtiment"));

        List<MeasurementDTO> readings = consumptionClient.getByBuilding(buildingId).stream()
                .filter(m -> m.measuredAt() != null && YearMonth.from(m.measuredAt()).equals(month))
                .filter(m -> !"INVALID".equalsIgnoreCase(m.status()))
                .toList();
        if (readings.isEmpty()) {
            throw new ResourceNotFoundException("Aucun relevé exploitable sur " + month);
        }

        LocalDate last = readings.stream()
                .map(m -> m.measuredAt().toLocalDate())
                .max(Comparator.naturalOrder()).orElseThrow();
        double consumed = readings.stream()
                .filter(m -> m.consumptionM3() != null)
                .mapToDouble(m -> m.consumptionM3().doubleValue()).sum();
        double daily = consumed / last.getDayOfMonth();
        double projected = round(daily * month.lengthOfMonth());
        long referenceDays = ChronoUnit.DAYS.between(reference.getPeriodStart(), reference.getPeriodEnd()) + 1;
        double quota = round(reference.getQuotaM3() / referenceDays * month.lengthOfMonth());

        // Simulation : la facture n'est pas enregistrée
        WaterInvoice simulation = new WaterInvoice();
        calculator.apply(simulation, reference.getTariffPlan(), projected, quota);
        BigDecimal amount = simulation.getTotalAmount();

        String risk = consumed > quota ? "EXCEEDED" : projected > quota ? "WARNING" : "OK";
        LocalDate exceededOn = null;
        if (daily > 0 && projected > quota) {
            exceededOn = month.atDay((int) Math.min(month.lengthOfMonth(), Math.floor(quota / daily) + 1));
        }
        return new InvoiceProjectionDTO(buildingId, month.toString(), last, consumed,
                round(daily), projected, quota, amount, risk, exceededOn);
    }

    private double round(double v) {
        return Math.round(v * 100) / 100.0;
    }
}
