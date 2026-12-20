package com.aquasentinel.serviceconsommation.service;

import com.aquasentinel.serviceconsommation.client.BuildingClient;
import com.aquasentinel.serviceconsommation.client.BuildingClient.MeterDto;
import com.aquasentinel.serviceconsommation.exception.ConflictException;
import com.aquasentinel.serviceconsommation.exception.NotFoundException;
import com.aquasentinel.serviceconsommation.exception.ServiceUnavailableException;
import com.aquasentinel.serviceconsommation.exception.UnprocessableException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;

// S1 : avant d'enregistrer un releve on verifie dans Building que le batiment est actif
// et que le compteur est bien son compteur actif
@Slf4j
@Service
@RequiredArgsConstructor
public class BuildingCheckService {

    private final BuildingClient buildingClient;

    public MeterDto checkActiveMeter(Long buildingId, String meterRef, LocalDateTime measuredAt) {
        String query = "{ buildingById(id: " + buildingId + ") { id code status } "
                + "metersByBuilding(buildingId: " + buildingId + ") { meterRef status initialIndexM3 installedAt } }";

        BuildingClient.GraphQlResponse response;
        try {
            response = buildingClient.query(Map.of("query", query));
        } catch (Exception e) {
            // retry Feign epuise ou circuit ouvert : on ne peut pas valider le releve
            log.warn("[S1] Building indisponible : {}", e.getMessage());
            throw new ServiceUnavailableException("Building Service indisponible, relevé non enregistré. Réessayez plus tard.");
        }

        if (response == null || response.data() == null || response.data().buildingById() == null) {
            throw new NotFoundException("Bâtiment introuvable : " + buildingId);
        }
        BuildingClient.BuildingDto building = response.data().buildingById();
        if (!"ACTIVE".equals(building.status())) {
            throw new ConflictException("Le bâtiment " + building.code() + " est " + building.status()
                    + " : les relevés sont bloqués");
        }

        MeterDto meter = null;
        if (response.data().metersByBuilding() != null) {
            for (MeterDto m : response.data().metersByBuilding()) {
                if (m.meterRef().equals(meterRef)) {
                    meter = m;
                }
            }
        }
        if (meter == null) {
            throw new UnprocessableException("Le compteur " + meterRef + " n'appartient pas au bâtiment " + building.code());
        }
        if (!"ACTIVE".equals(meter.status())) {
            throw new UnprocessableException("Le compteur " + meterRef + " n'est plus actif (" + meter.status() + ")");
        }
        if (meter.installedAt() != null && measuredAt.toLocalDate().isBefore(LocalDate.parse(meter.installedAt()))) {
            throw new UnprocessableException("Relevé daté avant l'installation du compteur (" + meter.installedAt() + ")");
        }
        return meter;
    }
}
