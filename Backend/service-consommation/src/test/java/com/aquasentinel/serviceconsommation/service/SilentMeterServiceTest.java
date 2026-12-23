package com.aquasentinel.serviceconsommation.service;

import com.aquasentinel.serviceconsommation.client.BuildingClient;
import com.aquasentinel.serviceconsommation.client.BuildingClient.BuildingDto;
import com.aquasentinel.serviceconsommation.client.BuildingClient.MeterDto;
import com.aquasentinel.serviceconsommation.client.MaintenanceClient;
import com.aquasentinel.serviceconsommation.client.MaintenanceClient.RequestDto;
import com.aquasentinel.serviceconsommation.entity.WaterMeasurement;
import com.aquasentinel.serviceconsommation.exception.ServiceUnavailableException;
import com.aquasentinel.serviceconsommation.repository.WaterMeasurementRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SilentMeterServiceTest {

    @Mock
    private WaterMeasurementRepository measurementRepo;

    @Mock
    private BuildingClient buildingClient;

    @Mock
    private MaintenanceClient maintenanceClient;

    @InjectMocks
    private SilentMeterService service;

    // B1 : un compteur releve hier et un compteur muet depuis 10 jours, B2 : compteur jamais releve, B3 : inactif
    private void batiments() {
        when(buildingClient.query(any())).thenAnswer(i -> {
            String query = ((Map<String, String>) i.getArgument(0)).get("query");
            List<BuildingDto> buildings = null;
            List<MeterDto> meters = null;
            if (query.contains("buildings")) {
                buildings = List.of(new BuildingDto("1", "B1", "ACTIVE", null, null),
                        new BuildingDto("2", "B2", "ACTIVE", null, null),
                        new BuildingDto("3", "B3", "INACTIVE", null, null));
            } else if (query.contains("buildingId: 1")) {
                meters = List.of(new MeterDto("OK", "ACTIVE", 0.0, "2026-01-01"),
                        new MeterDto("MUET", "ACTIVE", 0.0, "2026-01-01"),
                        new MeterDto("VIEUX", "REPLACED", 0.0, "2025-01-01"));
            } else {
                meters = List.of(new MeterDto("JAMAIS", "ACTIVE", 0.0, LocalDate.now().minusDays(30).toString()));
            }
            return new BuildingClient.GraphQlResponse(new BuildingClient.Data(null, meters, buildings), null);
        });
        when(measurementRepo.findFirstByMeterRefAndStatusInOrderByMeasuredAtDesc(any(), anyList())).thenReturn(Optional.empty());
        dernierReleve("OK", 1);
        dernierReleve("MUET", 10);
    }

    private void dernierReleve(String meterRef, int days) {
        when(measurementRepo.findFirstByMeterRefAndStatusInOrderByMeasuredAtDesc(eq(meterRef), anyList()))
                .thenReturn(Optional.of(WaterMeasurement.builder().measuredAt(LocalDateTime.now().minusDays(days)).build()));
    }

    @Test
    void listeLesCompteursMuets_etSignaleLesInterventions() {
        batiments();
        when(maintenanceClient.findAll()).thenReturn(List.of(
                new RequestDto(1L, 1L, "COMPLETED"), new RequestDto(2L, 2L, "ASSIGNED")));

        SilentMeterService.Result r = service.findSilentMeters(7);

        assertTrue(r.maintenanceDisponible());
        assertEquals(2, r.meters().size());
        assertEquals("MUET", r.meters().get(0).meterRef());
        assertEquals("A_VERIFIER", r.meters().get(0).verdict());
        assertEquals("JAMAIS", r.meters().get(1).meterRef());
        assertEquals(30L, r.meters().get(1).silentDays());
        assertEquals("INTERVENTION_EN_COURS", r.meters().get(1).verdict());
    }

    @Test
    void maintenanceIndisponible_listeQuandMeme() {
        batiments();
        when(maintenanceClient.findAll()).thenThrow(new RuntimeException("timeout"));

        SilentMeterService.Result r = service.findSilentMeters(7);

        assertFalse(r.maintenanceDisponible());
        assertEquals(2, r.meters().size());
    }

    @Test
    void buildingIndisponible_503() {
        when(buildingClient.query(any())).thenThrow(new RuntimeException("timeout"));
        assertThrows(ServiceUnavailableException.class, () -> service.findSilentMeters(7));
    }

    @Test
    void joursInvalides_400() {
        assertThrows(IllegalArgumentException.class, () -> service.findSilentMeters(0));
    }
}
