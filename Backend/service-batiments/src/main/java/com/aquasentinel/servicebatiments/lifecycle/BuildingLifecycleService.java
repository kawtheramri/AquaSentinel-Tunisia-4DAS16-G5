package com.aquasentinel.servicebatiments.lifecycle;

import com.aquasentinel.servicebatiments.messaging.BuildingUpdatedEvent;
import entity.Building;
import entity.ManagerAssignment;
import entity.Meter;
import entity.MeterReplacement;
import entity.ProcessedEvent;
import entity.enums.BuildingStatus;
import entity.enums.MeterStatus;
import exception.BusinessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import repository.BuildingRepository;
import repository.MeterReplacementRepository;
import repository.MeterRepository;
import repository.OpenAssignmentRepository;
import repository.ProcessedEventRepository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class BuildingLifecycleService {

    private static final Logger log = LoggerFactory.getLogger(BuildingLifecycleService.class);

    private final BuildingRepository buildingRepository;
    private final MeterRepository meterRepository;
    private final MeterReplacementRepository replacementRepository;
    private final OpenAssignmentRepository assignmentRepository;
    private final ProcessedEventRepository processedRepository;
    private final LifecycleChecks checks;
    private final ApplicationEventPublisher events;

    public BuildingLifecycleService(BuildingRepository buildingRepository, MeterRepository meterRepository,
                                    MeterReplacementRepository replacementRepository,
                                    OpenAssignmentRepository assignmentRepository,
                                    ProcessedEventRepository processedRepository,
                                    LifecycleChecks checks, ApplicationEventPublisher events) {
        this.buildingRepository = buildingRepository;
        this.meterRepository = meterRepository;
        this.replacementRepository = replacementRepository;
        this.assignmentRepository = assignmentRepository;
        this.processedRepository = processedRepository;
        this.checks = checks;
        this.events = events;
    }

    // ---------- Sync 1 : remplacer un compteur (appel a Water Consumption) ----------
    public MeterReplacement replaceMeterWithReading(Long buildingId, Long oldMeterId, String newMeterRef,
                                                    Double newInitialIndexM3, LocalDate installedAt) {
        Building building = findBuilding(buildingId);
        if (building.getStatus() == BuildingStatus.INACTIVE) {
            throw conflict("Le bâtiment " + building.getCode() + " est inactif : remplacement impossible");
        }
        Meter oldMeter = meterRepository.findById(oldMeterId)
                .orElseThrow(() -> new BusinessException(BusinessException.NOT_FOUND, "Compteur introuvable : " + oldMeterId));
        if (!oldMeter.getBuilding().getId().equals(buildingId)) {
            throw conflict("Le compteur " + oldMeter.getMeterRef() + " n'appartient pas au bâtiment " + building.getCode());
        }
        if (oldMeter.getStatus() != MeterStatus.ACTIVE) {
            throw conflict("Le compteur " + oldMeter.getMeterRef() + " n'est pas actif (" + oldMeter.getStatus() + ")");
        }
        if (newMeterRef == null || newMeterRef.isBlank()) {
            throw new BusinessException(BusinessException.BAD_REQUEST, "La référence du nouveau compteur est obligatoire");
        }
        if (meterRepository.existsByMeterRef(newMeterRef)) {
            throw conflict("La référence " + newMeterRef + " est déjà utilisée");
        }
        if (newInitialIndexM3 == null || newInitialIndexM3 < 0) {
            throw new BusinessException(BusinessException.BAD_REQUEST, "L'index initial du nouveau compteur doit être >= 0");
        }

        // index de cloture : dernier releve de l'ancien compteur dans Water (503 si Water ne repond pas)
        Double lastIndex = checks.lastIndex(oldMeter.getMeterRef());
        double finalIndex = lastIndex != null ? lastIndex : oldMeter.getInitialIndexM3();
        if (finalIndex < oldMeter.getInitialIndexM3()) {
            throw conflict("Index incohérent : dernier relevé " + finalIndex
                    + " m3 inférieur à l'index initial " + oldMeter.getInitialIndexM3() + " m3");
        }

        Meter newMeter = new Meter();
        newMeter.setMeterRef(newMeterRef);
        newMeter.setInitialIndexM3(newInitialIndexM3);
        newMeter.setInstalledAt(installedAt != null ? installedAt : LocalDate.now());
        building.replaceMeter(oldMeter, newMeter);
        meterRepository.save(oldMeter);
        meterRepository.save(newMeter);

        MeterReplacement r = new MeterReplacement();
        r.setBuildingId(buildingId);
        r.setOldMeterId(oldMeter.getId());
        r.setOldMeterRef(oldMeter.getMeterRef());
        r.setNewMeterId(newMeter.getId());
        r.setNewMeterRef(newMeterRef);
        r.setOldInitialIndexM3(oldMeter.getInitialIndexM3());
        r.setFinalIndexM3(finalIndex);
        r.setConsumedM3(round(finalIndex - oldMeter.getInitialIndexM3()));
        r.setNewInitialIndexM3(newInitialIndexM3);
        r.setIndexSource(lastIndex != null ? "WATER_READING" : "NO_READING");
        r.setReplacedAt(LocalDateTime.now());
        replacementRepository.save(r);

        publish(building, "METER_REPLACED", newMeterRef, oldMeter.getMeterRef(), finalIndex);
        return r;
    }

    @Transactional(readOnly = true)
    public List<MeterReplacement> replacements(Long buildingId) {
        findBuilding(buildingId);
        return replacementRepository.findByBuildingIdOrderByReplacedAtDesc(buildingId);
    }

    // ---------- Sync 2 : desactiver / supprimer (appels a Maintenance et Water) ----------
    public Building deactivateBuildingSafely(Long id) {
        Building building = findBuilding(id);
        if (building.getStatus() == BuildingStatus.INACTIVE) {
            throw conflict("Le bâtiment " + building.getCode() + " est déjà inactif");
        }
        List<Long> open = checks.interventions(id, true);
        if (!open.isEmpty()) {
            throw conflict("Désactivation refusée : " + open.size() + " intervention(s) ouverte(s) " + open);
        }
        building.deactivate();
        buildingRepository.save(building);
        publish(building, "STATUS_CHANGED", activeMeterRef(id), null, null);
        return building;
    }

    public boolean deleteBuilding(Long id) {
        Building building = findBuilding(id);
        int readings = checks.measurementsCount(id);
        if (readings > 0) {
            throw conflict("Suppression refusée : " + readings
                    + " relevé(s) de consommation existent pour ce bâtiment, désactivez-le plutôt");
        }
        List<Long> interventions = checks.interventions(id, false);
        if (!interventions.isEmpty()) {
            throw conflict("Suppression refusée : le bâtiment a un historique d'interventions " + interventions);
        }
        building.setStatus(BuildingStatus.INACTIVE);
        publish(building, "DELETED", null, null, null);
        replacementRepository.deleteByBuildingId(id);
        buildingRepository.delete(building);
        return true;
    }

    // ---------- Async 2 : un gestionnaire est desactive dans User ----------
    public String onManagerDeactivated(String eventId, Long managerId) {
        if (processedRepository.existsById(eventId)) {
            return "DOUBLON_IGNORE";
        }
        List<ManagerAssignment> open = assignmentRepository.findByManagerIdAndUnassignedAtIsNull(managerId);
        int toAssign = 0;
        for (ManagerAssignment a : open) {
            a.setUnassignedAt(LocalDateTime.now());
            Building b = a.getBuilding();
            if (b.getStatus() == BuildingStatus.ACTIVE) {
                b.setStatus(BuildingStatus.TO_ASSIGN);
                toAssign++;
            }
            publish(b, "MANAGER_REMOVED", activeMeterRef(b.getId()), null, null);
        }
        processedRepository.save(new ProcessedEvent(eventId, "user.deactivated", LocalDateTime.now()));
        log.info("[Building] gestionnaire {} désactivé : {} affectation(s) fermée(s), {} bâtiment(s) TO_ASSIGN",
                managerId, open.size(), toAssign);
        return open.size() + " affectation(s) fermée(s), " + toAssign + " bâtiment(s) TO_ASSIGN";
    }

    // ---------- outils ----------
    private Building findBuilding(Long id) {
        return buildingRepository.findById(id)
                .orElseThrow(() -> new BusinessException(BusinessException.NOT_FOUND, "Bâtiment introuvable : " + id));
    }

    private String activeMeterRef(Long buildingId) {
        List<Meter> active = meterRepository.findByBuildingIdAndStatus(buildingId, MeterStatus.ACTIVE);
        return active.isEmpty() ? null : active.get(0).getMeterRef();
    }

    // l'evenement part vers RabbitMQ seulement apres le commit (BuildingEventPublisher)
    private void publish(Building b, String change, String activeRef, String oldRef, Double finalIndex) {
        events.publishEvent(new BuildingUpdatedEvent(UUID.randomUUID().toString(), "building.updated", change,
                b.getId(), b.getCode(), b.getStatus().name(), activeRef, oldRef, finalIndex, LocalDateTime.now()));
    }

    private BusinessException conflict(String message) {
        return new BusinessException(BusinessException.CONFLICT, message);
    }

    private static double round(double v) {
        return Math.round(v * 1000) / 1000.0;
    }
}
