package com.aquasentinel.serviceconsommation.service;

import com.aquasentinel.serviceconsommation.client.BuildingClient.MeterDto;
import com.aquasentinel.serviceconsommation.entity.MeasureStatus;
import com.aquasentinel.serviceconsommation.entity.MeasurementCorrection;
import com.aquasentinel.serviceconsommation.entity.WaterMeasurement;
import com.aquasentinel.serviceconsommation.exception.ConflictException;
import com.aquasentinel.serviceconsommation.exception.NotFoundException;
import com.aquasentinel.serviceconsommation.exception.UnprocessableException;
import com.aquasentinel.serviceconsommation.messaging.MeasurementOutbox;
import com.aquasentinel.serviceconsommation.repository.MeasurementCorrectionRepository;
import com.aquasentinel.serviceconsommation.repository.WaterMeasurementRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class WaterMeasurementService {

    private final WaterMeasurementRepository measurementRepo;
    private final MeasurementCorrectionRepository correctionRepo;
    private final BuildingCheckService buildingCheck;
    private final MeasurementOutbox outbox;

    // ---------- CRUD ----------
    public List<WaterMeasurement> findAll() {
        return measurementRepo.findAll();
    }

    public List<WaterMeasurement> findByBuilding(Long buildingId) {
        return measurementRepo.findByBuildingIdOrderByMeasuredAtDesc(buildingId);
    }

    public WaterMeasurement findById(Long id) {
        return measurementRepo.findById(id)
                .orElseThrow(() -> new NotFoundException("Relevé introuvable : " + id));
    }

    // S1 : enregistrer un releve (verification synchrone dans Building) + A1 (evenement via l'outbox)
    @Transactional
    public WaterMeasurement create(WaterMeasurement m) {
        if (m.getMeasuredAt().isAfter(LocalDateTime.now())) {
            throw new UnprocessableException("La date du relevé ne peut pas être dans le futur");
        }
        MeterDto meter = buildingCheck.checkActiveMeter(m.getBuildingId(), m.getMeterRef(), m.getMeasuredAt());

        if (measurementRepo.existsByMeterRefAndMeasuredAt(m.getMeterRef(), m.getMeasuredAt())) {
            throw new ConflictException("Un relevé existe déjà pour le compteur " + m.getMeterRef()
                    + " à " + m.getMeasuredAt());
        }
        Optional<WaterMeasurement> last = lastUsable(m.getMeterRef());
        if (last.isPresent() && m.getMeasuredAt().isBefore(last.get().getMeasuredAt())) {
            throw new ConflictException("Relevé antérieur au dernier relevé du compteur (" + last.get().getMeasuredAt()
                    + ") : utilisez une correction");
        }

        // consommation depuis le releve precedent, ou depuis l'index initial du compteur (nouveau compteur)
        BigDecimal reference = last.map(WaterMeasurement::getIndexM3)
                .orElse(BigDecimal.valueOf(meter.initialIndexM3() == null ? 0 : meter.initialIndexM3()));
        BigDecimal consumption = m.getIndexM3().subtract(reference);

        m.setId(null);
        m.setCreatedAt(LocalDateTime.now());
        if (consumption.signum() < 0) {
            // index en baisse : on garde la trace mais le releve n'est pas exploite (pas d'evenement, pas de fausse alerte)
            m.setStatus(MeasureStatus.INVALID);
            m.setConsumptionM3(null);
            return measurementRepo.save(m);
        }
        m.setStatus(MeasureStatus.VALID);
        m.setConsumptionM3(consumption);
        WaterMeasurement saved = measurementRepo.save(m);

        double periodHours = last.map(p -> Duration.between(p.getMeasuredAt(), m.getMeasuredAt()).toMinutes() / 60.0)
                .orElse(24.0);
        outbox.addMeasurementRecorded(saved, periodHours);
        return saved;
    }

    // dernier index exploitable d'un compteur (utilise par Building lors d'un remplacement)
    public Map<String, Object> lastIndex(String meterRef) {
        WaterMeasurement m = lastUsable(meterRef)
                .orElseThrow(() -> new NotFoundException("Aucun relevé pour le compteur " + meterRef));
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("meterRef", meterRef);
        body.put("measurementId", m.getId());
        body.put("indexM3", m.getIndexM3());
        body.put("measuredAt", m.getMeasuredAt());
        return body;
    }

    private Optional<WaterMeasurement> lastUsable(String meterRef) {
        return measurementRepo.findFirstByMeterRefAndStatusInOrderByMeasuredAtDesc(
                meterRef, List.of(MeasureStatus.VALID, MeasureStatus.CORRECTED));
    }

    @Transactional
    public WaterMeasurement update(Long id, WaterMeasurement data) {
        WaterMeasurement m = findById(id);
        String oldMeterRef = m.getMeterRef();
        boolean keyChanged = !m.getMeterRef().equals(data.getMeterRef())
                || !m.getMeasuredAt().equals(data.getMeasuredAt());
        if (keyChanged && measurementRepo.existsByMeterRefAndMeasuredAt(data.getMeterRef(), data.getMeasuredAt())) {
            throw new ConflictException("Un relevé existe déjà pour le compteur " + data.getMeterRef()
                    + " à " + data.getMeasuredAt());
        }
        BigDecimal oldStart = startIndex(oldMeterRef);
        BigDecimal newStart = startIndex(data.getMeterRef());

        m.setBuildingId(data.getBuildingId());
        m.setMeterRef(data.getMeterRef());
        m.setIndexM3(data.getIndexM3());
        m.setMeasuredAt(data.getMeasuredAt());
        m.setSource(data.getSource());
        m.setRecordedBy(data.getRecordedBy());
        recalculate(m.getMeterRef(), newStart);
        if (!oldMeterRef.equals(m.getMeterRef())) {
            recalculate(oldMeterRef, oldStart);
        }
        return measurementRepo.save(m);
    }

    @Transactional
    public void delete(Long id) {
        WaterMeasurement m = findById(id);   // 404 si inexistant
        BigDecimal start = startIndex(m.getMeterRef());
        measurementRepo.delete(m);           // les corrections sont supprimées en cascade
        recalculate(m.getMeterRef(), start);
    }

    // ---------- Corrections ----------
    @Transactional
    public MeasurementCorrection addCorrection(Long measurementId, MeasurementCorrection correction) {
        WaterMeasurement m = findById(measurementId);
        BigDecimal start = startIndex(m.getMeterRef());

        correction.setId(null);
        correction.setMeasurement(m);
        correction.setOldIndexM3(m.getIndexM3());
        correction.setCorrectedAt(LocalDateTime.now());

        m.setIndexM3(correction.getNewIndexM3());
        m.setStatus(MeasureStatus.CORRECTED);
        recalculate(m.getMeterRef(), start);
        m.getCorrections().add(correction);

        return correctionRepo.save(correction);
    }

    public List<MeasurementCorrection> getCorrections(Long measurementId) {
        findById(measurementId);
        return correctionRepo.findByMeasurementIdOrderByCorrectedAtDesc(measurementId);
    }

    // index de départ du compteur = index du premier relevé - sa consommation (null si aucun relevé exploitable)
    private BigDecimal startIndex(String meterRef) {
        List<WaterMeasurement> usable = usableReadings(meterRef);
        if (usable.isEmpty()) {
            return null;
        }
        WaterMeasurement first = usable.get(0);
        return first.getConsumptionM3() == null ? first.getIndexM3() : first.getIndexM3().subtract(first.getConsumptionM3());
    }

    // un changement sur un relevé change aussi la consommation du suivant : on recalcule tout le compteur
    private void recalculate(String meterRef, BigDecimal startIndex) {
        BigDecimal previous = startIndex;
        for (WaterMeasurement m : usableReadings(meterRef)) {
            BigDecimal consumption = previous == null ? BigDecimal.ZERO : m.getIndexM3().subtract(previous);
            if (consumption.signum() < 0) {
                throw new IllegalArgumentException("Index incohérent : le relevé du " + m.getMeasuredAt() + " ("
                        + m.getIndexM3() + " m3) serait inférieur au précédent (" + previous + " m3)");
            }
            m.setConsumptionM3(consumption);
            previous = m.getIndexM3();
        }
    }

    private List<WaterMeasurement> usableReadings(String meterRef) {
        return measurementRepo.findByMeterRefAndStatusInOrderByMeasuredAtAsc(
                meterRef, List.of(MeasureStatus.VALID, MeasureStatus.CORRECTED));
    }
}
