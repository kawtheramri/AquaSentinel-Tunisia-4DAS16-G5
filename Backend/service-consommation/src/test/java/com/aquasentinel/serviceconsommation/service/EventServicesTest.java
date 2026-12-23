package com.aquasentinel.serviceconsommation.service;

import com.aquasentinel.serviceconsommation.entity.ConsumptionSummary;
import com.aquasentinel.serviceconsommation.entity.LeakLoss;
import com.aquasentinel.serviceconsommation.entity.PeriodType;
import com.aquasentinel.serviceconsommation.messaging.BuildingUpdatedEvent;
import com.aquasentinel.serviceconsommation.messaging.LeakResolvedEvent;
import com.aquasentinel.serviceconsommation.repository.ConsumptionSummaryRepository;
import com.aquasentinel.serviceconsommation.repository.LeakLossRepository;
import com.aquasentinel.serviceconsommation.repository.ProcessedEventRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

// A2 (building.updated) et A3 (leak.resolved)
@ExtendWith(MockitoExtension.class)
class EventServicesTest {

    private static final LocalDateTime DATE = LocalDateTime.of(2026, 12, 15, 10, 0);

    @Mock
    private ProcessedEventRepository processedRepo;

    @Mock
    private ConsumptionSummaryRepository summaryRepo;

    @Mock
    private ConsumptionSummaryService summaryService;

    @Mock
    private LeakLossRepository leakLossRepo;

    @InjectMocks
    private BuildingEventService buildingEventService;

    @InjectMocks
    private LeakLossService leakLossService;

    @Test
    void compteurRemplace_bilanDeClotureDuMois() {
        when(summaryService.compute(1L, PeriodType.MONTH, LocalDate.of(2026, 12, 1)))
                .thenReturn(ConsumptionSummary.builder().totalM3(BigDecimal.TEN).build());

        String result = buildingEventService.handle(new BuildingUpdatedEvent("e1", "METER_REPLACED", 1L, "ACTIVE", DATE));

        assertTrue(result.startsWith("BILAN_DE_CLOTURE"));
        verify(processedRepo).save(any());
    }

    @Test
    void batimentSupprime_bilansSupprimes() {
        buildingEventService.handle(new BuildingUpdatedEvent("e2", "DELETED", 1L, "INACTIVE", DATE));
        verify(summaryRepo).deleteByBuildingId(1L);
        verifyNoInteractions(summaryService);
    }

    @Test
    void autreChangement_ignore() {
        assertEquals("IGNORE", buildingEventService.handle(
                new BuildingUpdatedEvent("e3", "MANAGER_REMOVED", 1L, "TO_ASSIGN", DATE)));
        verifyNoInteractions(summaryService, summaryRepo);
    }

    @Test
    void evenementDejaTraite_ignore() {
        when(processedRepo.existsById("e4")).thenReturn(true);

        assertEquals("DOUBLON_IGNORE", buildingEventService.handle(
                new BuildingUpdatedEvent("e4", "DELETED", 1L, "INACTIVE", DATE)));
        assertEquals("DOUBLON_IGNORE", leakLossService.handle(new LeakResolvedEvent("e4", "f1", 1L, 2.0, 60.0, DATE)));
        verifyNoInteractions(summaryRepo, leakLossRepo);
    }

    @Test
    void fuiteReparee_perteEnregistree() {
        // 60 m3 par mois -> 2 m3 par jour, pendant 2 jours
        assertEquals("PERTE_ENREGISTREE (4.0 m3)",
                leakLossService.handle(new LeakResolvedEvent("e5", "f1", 1L, 2.0, 60.0, DATE)));

        ArgumentCaptor<LeakLoss> saved = ArgumentCaptor.forClass(LeakLoss.class);
        verify(leakLossRepo).save(saved.capture());
        assertEquals(2.0, saved.getValue().getLossM3Day());
        assertEquals(DATE.minusDays(2), saved.getValue().getStartedAt());
    }
}
