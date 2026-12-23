package com.aquasentinel.serviceconsommation.service;

import com.aquasentinel.serviceconsommation.entity.ConsumptionSummary;
import com.aquasentinel.serviceconsommation.entity.PeriodType;
import com.aquasentinel.serviceconsommation.entity.ProcessedEvent;
import com.aquasentinel.serviceconsommation.messaging.BuildingUpdatedEvent;
import com.aquasentinel.serviceconsommation.repository.ConsumptionSummaryRepository;
import com.aquasentinel.serviceconsommation.repository.ProcessedEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;

// A2 : un batiment change dans Building
// compteur remplace ou batiment desactive -> bilan de cloture du mois, batiment supprime -> bilans supprimes
@Service
@RequiredArgsConstructor
public class BuildingEventService {

    private final ProcessedEventRepository processedRepo;
    private final ConsumptionSummaryRepository summaryRepo;
    private final ConsumptionSummaryService summaryService;

    @Transactional
    public String handle(BuildingUpdatedEvent e) {
        if (processedRepo.existsById(e.eventId())) {
            return "DOUBLON_IGNORE";
        }
        processedRepo.save(new ProcessedEvent(e.eventId(), "building.updated", LocalDateTime.now()));

        boolean deactivated = "STATUS_CHANGED".equals(e.change()) && "INACTIVE".equals(e.status());
        if ("METER_REPLACED".equals(e.change()) || deactivated) {
            LocalDate monthStart = e.occurredAt().toLocalDate().withDayOfMonth(1);
            ConsumptionSummary s = summaryService.compute(e.buildingId(), PeriodType.MONTH, monthStart);
            return "BILAN_DE_CLOTURE (" + s.getTotalM3() + " m3)";
        }
        if ("DELETED".equals(e.change())) {
            summaryRepo.deleteByBuildingId(e.buildingId());
            return "BILANS_SUPPRIMES";
        }
        return "IGNORE";
    }
}
