package com.aquasentinel.servicebatiments.lifecycle;

import com.aquasentinel.servicebatiments.lifecycle.client.LifecycleMaintenanceClient;
import com.aquasentinel.servicebatiments.lifecycle.client.LifecycleWaterClient;
import com.fasterxml.jackson.databind.JsonNode;
import exception.BusinessException;
import feign.FeignException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

// appels synchrones vers Water Consumption et Maintenance.
// Pas de fallback : ces actions modifient ou suppriment des donnees, on refuse si un service ne repond pas.
@Component
public class LifecycleChecks {

    private static final Logger log = LoggerFactory.getLogger(LifecycleChecks.class);
    private static final Set<String> CLOSED = Set.of("COMPLETED", "CANCELLED");

    private final LifecycleWaterClient waterClient;
    private final LifecycleMaintenanceClient maintenanceClient;

    public LifecycleChecks(LifecycleWaterClient waterClient, LifecycleMaintenanceClient maintenanceClient) {
        this.waterClient = waterClient;
        this.maintenanceClient = maintenanceClient;
    }

    // dernier index du compteur dans Water, null si le compteur n'a aucun releve
    public Double lastIndex(String meterRef) {
        try {
            JsonNode last = waterClient.lastIndex(meterRef);
            return last.path("indexM3").asDouble();
        } catch (FeignException.NotFound e) {
            return null;
        } catch (Exception e) {
            throw unavailable("Water Consumption", e);
        }
    }

    public int measurementsCount(Long buildingId) {
        try {
            JsonNode list = waterClient.measurements(buildingId);
            return list.isArray() ? list.size() : 0;
        } catch (Exception e) {
            throw unavailable("Water Consumption", e);
        }
    }

    // ids des interventions du batiment (seulement les ouvertes si openOnly)
    public List<Long> interventions(Long buildingId, boolean openOnly) {
        JsonNode list;
        try {
            list = maintenanceClient.requests();
        } catch (Exception e) {
            throw unavailable("Maintenance", e);
        }
        List<Long> ids = new ArrayList<>();
        for (JsonNode r : list) {
            if (r.path("buildingId").asLong() != buildingId) continue;
            if (openOnly && CLOSED.contains(r.path("status").asText())) continue;
            ids.add(r.path("id").asLong());
        }
        return ids;
    }

    private BusinessException unavailable(String service, Exception e) {
        log.warn("[Building] {} indisponible : {}", service, e.getMessage());
        return new BusinessException(BusinessException.SERVICE_UNAVAILABLE,
                service + " est indisponible, action annulée. Réessayez plus tard.");
    }
}
