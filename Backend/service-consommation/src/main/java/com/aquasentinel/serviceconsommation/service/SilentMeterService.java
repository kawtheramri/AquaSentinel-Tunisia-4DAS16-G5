package com.aquasentinel.serviceconsommation.service;

import com.aquasentinel.serviceconsommation.client.BuildingClient;
import io.swagger.v3.oas.annotations.media.Schema;
import com.aquasentinel.serviceconsommation.client.BuildingClient.BuildingDto;
import com.aquasentinel.serviceconsommation.client.BuildingClient.MeterDto;
import com.aquasentinel.serviceconsommation.client.MaintenanceClient;
import com.aquasentinel.serviceconsommation.client.MaintenanceClient.RequestDto;
import com.aquasentinel.serviceconsommation.entity.MeasureStatus;
import com.aquasentinel.serviceconsommation.entity.WaterMeasurement;
import com.aquasentinel.serviceconsommation.exception.ServiceUnavailableException;
import com.aquasentinel.serviceconsommation.repository.WaterMeasurementRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

// M2 : compteurs actifs (Building) sans releve depuis N jours, en tenant compte des interventions (Maintenance)
@Slf4j
@Service
@RequiredArgsConstructor
public class SilentMeterService {

    private final WaterMeasurementRepository measurementRepo;
    private final BuildingClient buildingClient;
    private final MaintenanceClient maintenanceClient;

    public record SilentMeter(Long buildingId, String buildingCode, String meterRef,
                              LocalDateTime lastReadingAt, Long silentDays, String verdict) {}

    @Schema(name = "CompteursSilencieux")
    public record Result(int days, boolean maintenanceDisponible, List<SilentMeter> meters) {}

    public Result findSilentMeters(int days) {
        if (days < 1) {
            throw new IllegalArgumentException("days doit être supérieur ou égal à 1");
        }

        List<SilentMeter> silent = new ArrayList<>();
        for (BuildingDto b : query("{ buildings { id code status } }").buildings()) {
            if (!"ACTIVE".equals(b.status())) {
                continue;
            }
            Long buildingId = Long.valueOf(b.id());
            for (MeterDto meter : query("{ metersByBuilding(buildingId: " + b.id()
                    + ") { meterRef status installedAt } }").metersByBuilding()) {
                if (!"ACTIVE".equals(meter.status())) {
                    continue;
                }
                LocalDateTime last = measurementRepo.findFirstByMeterRefAndStatusInOrderByMeasuredAtDesc(
                                meter.meterRef(), List.of(MeasureStatus.VALID, MeasureStatus.CORRECTED))
                        .map(WaterMeasurement::getMeasuredAt).orElse(null);
                Long silentDays = silentDays(last, meter.installedAt());
                if (silentDays == null || silentDays >= days) {
                    silent.add(new SilentMeter(buildingId, b.code(), meter.meterRef(), last, silentDays, "A_VERIFIER"));
                }
            }
        }

        Set<Long> inProgress = buildingsWithOpenRequest();
        if (inProgress == null) {
            return new Result(days, false, silent);
        }
        List<SilentMeter> checked = silent.stream()
                .map(s -> inProgress.contains(s.buildingId())
                        ? new SilentMeter(s.buildingId(), s.buildingCode(), s.meterRef(), s.lastReadingAt(),
                                s.silentDays(), "INTERVENTION_EN_COURS")
                        : s)
                .toList();
        return new Result(days, true, checked);
    }

    // depuis le dernier releve, ou depuis l'installation si le compteur n'a jamais ete releve
    private Long silentDays(LocalDateTime last, String installedAt) {
        if (last != null) {
            return ChronoUnit.DAYS.between(last, LocalDateTime.now());
        }
        return installedAt == null ? null : ChronoUnit.DAYS.between(LocalDate.parse(installedAt), LocalDate.now());
    }

    private BuildingClient.Data query(String query) {
        try {
            BuildingClient.Data data = buildingClient.query(Map.of("query", query)).data();
            if (data == null) {
                throw new IllegalStateException("réponse GraphQL sans données");
            }
            return data;
        } catch (Exception e) {
            log.warn("[M2] Building indisponible : {}", e.getMessage());
            throw new ServiceUnavailableException("Building Service indisponible. Réessayez plus tard.");
        }
    }

    // null si Maintenance ne repond pas : on renvoie quand meme la liste des compteurs
    private Set<Long> buildingsWithOpenRequest() {
        try {
            Set<Long> ids = new HashSet<>();
            for (RequestDto r : maintenanceClient.findAll()) {
                if (!"COMPLETED".equals(r.status()) && !"CANCELLED".equals(r.status())) {
                    ids.add(r.buildingId());
                }
            }
            return ids;
        } catch (Exception e) {
            log.warn("[M2] Maintenance indisponible : {}", e.getMessage());
            return null;
        }
    }
}
