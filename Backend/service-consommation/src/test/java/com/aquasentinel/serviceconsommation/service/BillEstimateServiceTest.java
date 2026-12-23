package com.aquasentinel.serviceconsommation.service;

import com.aquasentinel.serviceconsommation.client.BillingClient;
import com.aquasentinel.serviceconsommation.client.BillingClient.TariffPlanDto;
import com.aquasentinel.serviceconsommation.client.BillingClient.TierDto;
import com.aquasentinel.serviceconsommation.client.BuildingClient;
import com.aquasentinel.serviceconsommation.client.BuildingClient.BuildingDto;
import com.aquasentinel.serviceconsommation.entity.WaterMeasurement;
import com.aquasentinel.serviceconsommation.exception.NotFoundException;
import com.aquasentinel.serviceconsommation.exception.ServiceUnavailableException;
import com.aquasentinel.serviceconsommation.exception.UnprocessableException;
import com.aquasentinel.serviceconsommation.repository.WaterMeasurementRepository;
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
class BillEstimateServiceTest {

    private static final LocalDate NOVEMBRE = LocalDate.of(2026, 11, 1);

    @Mock
    private WaterMeasurementRepository measurementRepo;

    @Mock
    private BuildingClient buildingClient;

    @Mock
    private BillingClient billingClient;

    @InjectMocks
    private BillEstimateService service;

    private void batiment(BuildingDto building) {
        when(buildingClient.query(any())).thenReturn(
                new BuildingClient.GraphQlResponse(new BuildingClient.Data(building, null, null), null));
    }

    private TariffPlanDto plan(Long id, String category, boolean active) {
        return new TariffPlanDto(id, category, new BigDecimal("5"), new BigDecimal("0.10"), LocalDate.of(2026, 1, 1),
                active, List.of(new TierDto(2, null, new BigDecimal("2")), new TierDto(1, new BigDecimal("20"), new BigDecimal("1"))));
    }

    @Test
    void projetteLeMoisEtAppliqueLesTranches() {
        // categorie inconnue de Billing : on utilise le type (APARTMENT_BUILDING -> DOMESTIC)
        batiment(new BuildingDto("1", "B1", "ACTIVE", "APARTMENT_BUILDING", "RESIDENTIEL"));
        when(billingClient.findTariffPlans()).thenReturn(List.of(
                plan(1L, "DOMESTIC", false), plan(2L, "HOTEL", true), plan(3L, "DOMESTIC", true)));
        when(measurementRepo.findByBuildingIdAndMeasuredAtBetween(eq(1L), any(), any())).thenReturn(List.of(
                WaterMeasurement.builder().consumptionM3(new BigDecimal("4")).measuredAt(LocalDateTime.of(2026, 11, 5, 8, 0)).build(),
                WaterMeasurement.builder().consumptionM3(new BigDecimal("6")).measuredAt(LocalDateTime.of(2026, 11, 10, 8, 0)).build(),
                WaterMeasurement.builder().consumptionM3(null).measuredAt(LocalDateTime.of(2026, 11, 12, 8, 0)).build()));

        BillEstimateService.Result r = service.estimate(1L, LocalDate.of(2026, 11, 15));

        // 10 m3 en 10 jours -> 30 m3 sur le mois : 20 x 1 + 10 x 2 = 40, + 5 de frais, + 10 % de taxe
        assertEquals("DOMESTIC", r.category());
        assertEquals(3L, r.tariffPlanId());
        assertEquals(0, new BigDecimal("30").compareTo(r.projectedM3()));
        assertEquals(0, new BigDecimal("40").compareTo(r.waterAmount()));
        assertEquals(0, new BigDecimal("4.5").compareTo(r.taxAmount()));
        assertEquals(0, new BigDecimal("49.5").compareTo(r.totalAmount()));
    }

    @Test
    void batimentInconnu_404() {
        batiment(null);
        assertThrows(NotFoundException.class, () -> service.estimate(1L, NOVEMBRE));
    }

    @Test
    void aucunPlanActif_422() {
        batiment(new BuildingDto("1", "B1", "ACTIVE", "HOTEL", null));
        when(billingClient.findTariffPlans()).thenReturn(List.of(plan(1L, "DOMESTIC", true)));
        assertThrows(UnprocessableException.class, () -> service.estimate(1L, NOVEMBRE));
    }

    @Test
    void aucunReleve_422() {
        batiment(new BuildingDto("1", "B1", "ACTIVE", "HOUSE", "DOMESTIC"));
        when(billingClient.findTariffPlans()).thenReturn(List.of(plan(1L, "DOMESTIC", true)));
        assertThrows(UnprocessableException.class, () -> service.estimate(1L, NOVEMBRE));
    }

    @Test
    void billingIndisponible_503() {
        batiment(new BuildingDto("1", "B1", "ACTIVE", "HOUSE", "DOMESTIC"));
        when(billingClient.findTariffPlans()).thenThrow(new RuntimeException("timeout"));
        assertThrows(ServiceUnavailableException.class, () -> service.estimate(1L, NOVEMBRE));
    }
}
