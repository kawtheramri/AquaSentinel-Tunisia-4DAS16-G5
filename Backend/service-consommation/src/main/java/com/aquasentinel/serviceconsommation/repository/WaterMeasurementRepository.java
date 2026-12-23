package com.aquasentinel.serviceconsommation.repository;

import com.aquasentinel.serviceconsommation.entity.MeasureStatus;
import com.aquasentinel.serviceconsommation.entity.WaterMeasurement;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface WaterMeasurementRepository extends JpaRepository<WaterMeasurement, Long> {

    List<WaterMeasurement> findByBuildingIdOrderByMeasuredAtDesc(Long buildingId);

    boolean existsByMeterRefAndMeasuredAt(String meterRef, LocalDateTime measuredAt);

    // releves exploitables d'un compteur dans l'ordre (pour recalculer les consommations)
    List<WaterMeasurement> findByMeterRefAndStatusInOrderByMeasuredAtAsc(String meterRef, List<MeasureStatus> statuses);

    List<WaterMeasurement> findByBuildingIdAndMeasuredAtBetween(Long buildingId, LocalDateTime start, LocalDateTime end);

    // dernier releve exploitable (VALID ou CORRECTED) d'un compteur
    Optional<WaterMeasurement> findFirstByMeterRefAndStatusInOrderByMeasuredAtDesc(String meterRef, List<MeasureStatus> statuses);
}
