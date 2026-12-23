package com.aquasentinel.serviceconsommation.service;

import com.aquasentinel.serviceconsommation.client.BuildingClient.MeterDto;
import com.aquasentinel.serviceconsommation.exception.ServiceUnavailableException;
import com.aquasentinel.serviceconsommation.messaging.MeasurementOutbox;
import com.aquasentinel.serviceconsommation.entity.MeasureSource;
import com.aquasentinel.serviceconsommation.entity.MeasureStatus;
import com.aquasentinel.serviceconsommation.entity.MeasurementCorrection;
import com.aquasentinel.serviceconsommation.entity.WaterMeasurement;
import com.aquasentinel.serviceconsommation.exception.ConflictException;
import com.aquasentinel.serviceconsommation.repository.MeasurementCorrectionRepository;
import com.aquasentinel.serviceconsommation.repository.WaterMeasurementRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WaterMeasurementServiceTest {

    @Mock
    private WaterMeasurementRepository measurementRepo;

    @Mock
    private MeasurementCorrectionRepository correctionRepo;

    @Mock
    private BuildingCheckService buildingCheck;

    @Mock
    private MeasurementOutbox outbox;

    @InjectMocks
    private WaterMeasurementService service;

    private WaterMeasurement newMeasurement(String index, LocalDateTime date) {
        return WaterMeasurement.builder()
                .buildingId(1L)
                .meterRef("CPT-001")
                .indexM3(new BigDecimal(index))
                .measuredAt(date)
                .source(MeasureSource.METER)
                .build();
    }

    private void meterActif(double initialIndex) {
        when(buildingCheck.checkActiveMeter(eq(1L), eq("CPT-001"), any()))
                .thenReturn(new MeterDto("CPT-001", "ACTIVE", initialIndex, "2026-01-01"));
    }

    @Test
    void create_calculeLaConsommationAvecLeRelevePrecedent_etPublie() {
        LocalDateTime date = LocalDateTime.of(2026, 11, 2, 8, 0);
        meterActif(0);
        WaterMeasurement previous = newMeasurement("100.000", date.minusDays(1));
        when(measurementRepo.findFirstByMeterRefAndStatusInOrderByMeasuredAtDesc(eq("CPT-001"), anyList()))
                .thenReturn(Optional.of(previous));
        when(measurementRepo.save(any())).thenAnswer(i -> i.getArgument(0));

        WaterMeasurement saved = service.create(newMeasurement("112.500", date));

        assertEquals(0, new BigDecimal("12.500").compareTo(saved.getConsumptionM3()));
        assertEquals(MeasureStatus.VALID, saved.getStatus());
        assertNotNull(saved.getCreatedAt());
        verify(outbox).addMeasurementRecorded(saved, 24.0);
    }

    @Test
    void create_premierReleve_consommationDepuisIndexInitialDuCompteur() {
        LocalDateTime date = LocalDateTime.of(2026, 11, 1, 8, 0);
        meterActif(80);
        when(measurementRepo.findFirstByMeterRefAndStatusInOrderByMeasuredAtDesc(eq("CPT-001"), anyList()))
                .thenReturn(Optional.empty());
        when(measurementRepo.save(any())).thenAnswer(i -> i.getArgument(0));

        WaterMeasurement saved = service.create(newMeasurement("100.000", date));

        assertEquals(0, new BigDecimal("20").compareTo(saved.getConsumptionM3()));
    }

    @Test
    void create_indexEnBaisse_invalideSansEvenement() {
        LocalDateTime date = LocalDateTime.of(2026, 11, 2, 8, 0);
        meterActif(0);
        when(measurementRepo.findFirstByMeterRefAndStatusInOrderByMeasuredAtDesc(eq("CPT-001"), anyList()))
                .thenReturn(Optional.of(newMeasurement("100.000", date.minusDays(1))));
        when(measurementRepo.save(any())).thenAnswer(i -> i.getArgument(0));

        WaterMeasurement saved = service.create(newMeasurement("90.000", date));

        assertEquals(MeasureStatus.INVALID, saved.getStatus());
        assertNull(saved.getConsumptionM3());
        verify(outbox, never()).addMeasurementRecorded(any(), anyDouble());
    }

    @Test
    void create_releveEnDouble_conflit() {
        LocalDateTime date = LocalDateTime.of(2026, 11, 1, 8, 0);
        meterActif(0);
        when(measurementRepo.existsByMeterRefAndMeasuredAt("CPT-001", date)).thenReturn(true);

        assertThrows(ConflictException.class, () -> service.create(newMeasurement("100.000", date)));
        verify(measurementRepo, never()).save(any());
    }

    @Test
    void create_buildingIndisponible_503() {
        LocalDateTime date = LocalDateTime.of(2026, 11, 1, 8, 0);
        when(buildingCheck.checkActiveMeter(any(), any(), any()))
                .thenThrow(new ServiceUnavailableException("Building indisponible"));

        assertThrows(ServiceUnavailableException.class, () -> service.create(newMeasurement("100.000", date)));
        verify(measurementRepo, never()).save(any());
    }

    // 3 releves : 100 -> 150 -> 180, avec un index initial de 90
    private List<WaterMeasurement> troisReleves() {
        LocalDateTime date = LocalDateTime.of(2026, 11, 1, 8, 0);
        List<WaterMeasurement> list = new ArrayList<>();
        String[][] values = {{"100", "10"}, {"150", "50"}, {"180", "30"}};
        for (int i = 0; i < values.length; i++) {
            WaterMeasurement m = newMeasurement(values[i][0], date.plusDays(i));
            m.setId(i + 1L);
            m.setStatus(MeasureStatus.VALID);
            m.setConsumptionM3(new BigDecimal(values[i][1]));
            list.add(m);
        }
        when(measurementRepo.findByMeterRefAndStatusInOrderByMeasuredAtAsc(eq("CPT-001"), anyList())).thenReturn(list);
        return list;
    }

    private MeasurementCorrection correction(String index) {
        MeasurementCorrection correction = new MeasurementCorrection();
        correction.setNewIndexM3(new BigDecimal(index));
        correction.setReason("Erreur de saisie");
        return correction;
    }

    @Test
    void addCorrection_recalculeAussiLeReleveSuivant() {
        List<WaterMeasurement> list = troisReleves();
        when(measurementRepo.findById(2L)).thenReturn(Optional.of(list.get(1)));
        when(correctionRepo.save(any())).thenAnswer(i -> i.getArgument(0));

        MeasurementCorrection saved = service.addCorrection(2L, correction("110"));

        assertEquals(new BigDecimal("150"), saved.getOldIndexM3());
        assertEquals(MeasureStatus.CORRECTED, list.get(1).getStatus());
        assertEquals(new BigDecimal("110"), list.get(1).getIndexM3());
        assertEquals(new BigDecimal("10"), list.get(1).getConsumptionM3());
        assertEquals(new BigDecimal("70"), list.get(2).getConsumptionM3());
    }

    @Test
    void addCorrection_premierReleve_gardeIndexInitial() {
        List<WaterMeasurement> list = troisReleves();
        when(measurementRepo.findById(1L)).thenReturn(Optional.of(list.get(0)));

        service.addCorrection(1L, correction("95"));

        assertEquals(new BigDecimal("5"), list.get(0).getConsumptionM3());
        assertEquals(new BigDecimal("55"), list.get(1).getConsumptionM3());
    }

    @Test
    void addCorrection_plusGrandQueLeSuivant_refuse() {
        List<WaterMeasurement> list = troisReleves();
        when(measurementRepo.findById(2L)).thenReturn(Optional.of(list.get(1)));

        assertThrows(IllegalArgumentException.class, () -> service.addCorrection(2L, correction("200")));
        verify(correctionRepo, never()).save(any());
    }

    @Test
    void delete_reporteLaConsommationSurLeSuivant() {
        List<WaterMeasurement> list = troisReleves();
        WaterMeasurement middle = list.get(1);
        when(measurementRepo.findById(2L)).thenReturn(Optional.of(middle));
        doAnswer(i -> list.remove(middle)).when(measurementRepo).delete(middle);

        service.delete(2L);

        assertEquals(new BigDecimal("80"), list.get(1).getConsumptionM3());
    }
}
