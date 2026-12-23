package com.aquasentinel.servicefacturation.service;

import com.aquasentinel.servicefacturation.client.ConsumptionClient;
import com.aquasentinel.servicefacturation.client.MeasurementDTO;
import com.aquasentinel.servicefacturation.dto.ConsumptionSummaryDTO;
import com.aquasentinel.servicefacturation.exception.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;

@Service
public class ConsumptionService {

    private final ConsumptionClient consumptionClient;

    public ConsumptionService(ConsumptionClient consumptionClient) {
        this.consumptionClient = consumptionClient;
    }

    public ConsumptionSummaryDTO summarize(Long buildingId, LocalDate start, LocalDate end) {
        if (buildingId == null || buildingId <= 0) {
            throw new IllegalArgumentException("Identifiant du bâtiment invalide");
        }
        if (end.isBefore(start)) {
            throw new IllegalArgumentException("La date de fin doit suivre la date de début");
        }

        List<MeasurementDTO> inPeriod = consumptionClient.getByBuilding(buildingId).stream()
                .filter(m -> m.measuredAt() != null)
                .filter(m -> !m.measuredAt().toLocalDate().isBefore(start)
                        && !m.measuredAt().toLocalDate().isAfter(end))
                .toList();

        // Les relevés INVALID ne sont jamais facturés
        List<MeasurementDTO> billable = inPeriod.stream()
                .filter(m -> !"INVALID".equalsIgnoreCase(m.status()))
                .toList();

        if (billable.isEmpty()) {
            throw new ResourceNotFoundException("Aucun relevé facturable sur la période");
        }

        BigDecimal total = billable.stream()
                .map(MeasurementDTO::consumptionM3)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        long days = ChronoUnit.DAYS.between(start, end) + 1;

        return new ConsumptionSummaryDTO(
                buildingId, start, end,
                billable.size(),
                inPeriod.size() - billable.size(),
                total,
                total.divide(BigDecimal.valueOf(days), 3, RoundingMode.HALF_UP));
    }
}
