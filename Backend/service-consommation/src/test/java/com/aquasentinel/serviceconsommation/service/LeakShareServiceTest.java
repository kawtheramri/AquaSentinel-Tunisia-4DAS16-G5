package com.aquasentinel.serviceconsommation.service;

import com.aquasentinel.serviceconsommation.client.LeakClient;
import com.aquasentinel.serviceconsommation.client.LeakClient.LeakDto;
import com.aquasentinel.serviceconsommation.entity.ConsumptionSummary;
import com.aquasentinel.serviceconsommation.entity.LeakLoss;
import com.aquasentinel.serviceconsommation.entity.WaterMeasurement;
import com.aquasentinel.serviceconsommation.exception.ServiceUnavailableException;
import com.aquasentinel.serviceconsommation.repository.LeakLossRepository;
import com.aquasentinel.serviceconsommation.repository.WaterMeasurementRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LeakShareServiceTest {

    @Mock
    private ConsumptionSummaryService summaryService;

    @Mock
    private LeakClient leakClient;

    @Mock
    private LeakLossRepository leakLossRepo;

    @Mock
    private WaterMeasurementRepository measurementRepo;

    @InjectMocks
    private LeakShareService service;

    @BeforeEach
    void bilanDeNovembre() {
        when(summaryService.findById(1L)).thenReturn(ConsumptionSummary.builder()
                .id(1L).buildingId(7L)
                .periodStart(LocalDate.of(2026, 11, 1)).periodEnd(LocalDate.of(2026, 11, 30))
                .totalM3(new BigDecimal("100.000")).build());
        // dernier releve le 26/11 : on ne compte pas les pertes apres cette date
        when(measurementRepo.findByBuildingIdAndMeasuredAtBetween(eq(7L), any(), any())).thenReturn(List.of(
                WaterMeasurement.builder().consumptionM3(BigDecimal.TEN).measuredAt(LocalDateTime.of(2026, 11, 26, 0, 0)).build()));
    }

    @Test
    void additionneFuitesOuvertesEtReparees_dansLaPeriode() {
        when(leakClient.findByBuilding(7L)).thenReturn(List.of(
                // ouverte depuis le 21/11 : 5 jours jusqu'au dernier releve
                new LeakDto("a", "NEW", 2.0, LocalDateTime.of(2026, 11, 21, 0, 0)),
                new LeakDto("b", "FALSE_POSITIVE", 50.0, LocalDateTime.of(2026, 11, 2, 0, 0))));
        // reparee : du 30/10 au 04/11, seulement 3 jours dans la periode
        when(leakLossRepo.findByBuildingId(7L)).thenReturn(List.of(
                new LeakLoss("c", 7L, 5.0, LocalDateTime.of(2026, 10, 30, 0, 0), LocalDateTime.of(2026, 11, 4, 0, 0))));

        LeakShareService.Result r = service.leakShare(1L);

        assertEquals(0, new BigDecimal("25").compareTo(r.leakM3()));
        assertEquals(0, new BigDecimal("75").compareTo(r.netM3()));
        assertEquals(0, new BigDecimal("25").compareTo(r.leakPct()));
        assertEquals(1, r.openLeaks());
        assertEquals(1, r.repairedLeaks());
    }

    @Test
    void perteLimiteeAuTotalMesure() {
        when(leakClient.findByBuilding(7L)).thenReturn(List.of(
                new LeakDto("a", "VERIFIED", 30.0, LocalDateTime.of(2026, 11, 1, 0, 0))));

        LeakShareService.Result r = service.leakShare(1L);

        assertEquals(0, new BigDecimal("100").compareTo(r.leakM3()));
        assertEquals(0, r.netM3().signum());
    }

    @Test
    void leakDetectionIndisponible_503() {
        when(leakClient.findByBuilding(7L)).thenThrow(new RuntimeException("timeout"));

        assertThrows(ServiceUnavailableException.class, () -> service.leakShare(1L));
    }
}
