package com.example.userservice.service;

import com.example.userservice.client.MaintenanceClient;
import com.example.userservice.dto.Remote;
import com.example.userservice.entity.*;
import com.example.userservice.messaging.UserRabbitConfig;
import com.example.userservice.repository.ProcessedEventRepository;
import com.example.userservice.repository.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Logique métier de A3 : la disponibilité des techniciens suit automatiquement
 * le cycle de vie des interventions publié par le service Maintenance.
 * Chaque événement n'est appliqué qu'une seule fois (table processed_event).
 */
@Service
public class TechnicianWorkloadSync {

    private final UserRepository users;
    private final ProcessedEventRepository processed;
    private final MaintenanceClient maintenance;

    public TechnicianWorkloadSync(UserRepository users, ProcessedEventRepository processed, MaintenanceClient maintenance) {
        this.users = users;
        this.processed = processed;
        this.maintenance = maintenance;
    }

    /** intervention.ready : l'intervention peut démarrer -> ses techniciens passent BUSY. */
    @Transactional
    public String onInterventionReady(String eventId, JsonNode event) {
        if (processed.existsById(eventId)) return "déjà traité";
        List<Long> ids = new ArrayList<>();
        event.path("technicianIds").forEach(n -> ids.add(n.asLong()));
        int busy = 0;
        for (Long id : ids) if (markBusy(id)) busy++;
        processed.save(new ProcessedEvent(eventId, UserRabbitConfig.RK_INTERVENTION_READY));
        return busy + " technicien(s) passé(s) BUSY";
    }

    /** intervention.reassigned : le nouveau technicien passe BUSY. */
    @Transactional
    public String onInterventionReassigned(String eventId, JsonNode event) {
        if (processed.existsById(eventId)) return "déjà traité";
        String outcome = event.path("outcome").asText("");
        String result = "aucun changement (" + outcome + ")";
        if ("REASSIGNED".equals(outcome) && event.hasNonNull("toTechnicianId")) {
            Long to = event.get("toTechnicianId").asLong();
            result = markBusy(to) ? "technicien " + to + " passé BUSY" : "technicien " + to + " déjà occupé";
        }
        processed.save(new ProcessedEvent(eventId, UserRabbitConfig.RK_INTERVENTION_REASSIGNED));
        return result;
    }

    /**
     * intervention.completed : +1 intervention terminée pour chaque technicien affecté,
     * puis retour à AVAILABLE s'il n'a plus d'intervention ouverte.
     * L'événement ne contient pas les techniciens : on les lit dans Maintenance (appel Feign).
     * Si Maintenance est indisponible, l'exception déclenche les tentatives puis la DLQ.
     */
    @Transactional
    public String onInterventionCompleted(String eventId, JsonNode event) {
        if (processed.existsById(eventId)) return "déjà traité";
        Long requestId = event.get("maintenanceRequestId").asLong();
        Remote.MaintenanceRequest request = maintenance.findById(requestId);

        Set<Long> technicianIds = new LinkedHashSet<>();
        request.safeAssignments().stream().filter(a -> a.unassignedAt() == null && a.technicianId() != null)
                .forEach(a -> technicianIds.add(a.technicianId()));

        List<Remote.MaintenanceRequest> all = technicianIds.isEmpty() ? List.of() : maintenance.findAll();
        int freed = 0;
        for (Long id : technicianIds) {
            TechnicianProfile p = profile(id);
            if (p == null) continue;
            p.incrementCompleted();
            boolean stillBusy = !WorkloadCalculator.activeFor(id, all).isEmpty();
            if (!stillBusy && p.getAvailability() == Availability.BUSY) {
                p.setAvailability(Availability.AVAILABLE);
                freed++;
            }
        }
        processed.save(new ProcessedEvent(eventId, UserRabbitConfig.RK_INTERVENTION_COMPLETED));
        return technicianIds.size() + " technicien(s) crédité(s), " + freed + " repassé(s) AVAILABLE";
    }

    private boolean markBusy(Long technicianId) {
        TechnicianProfile p = profile(technicianId);
        if (p == null || p.getAvailability() != Availability.AVAILABLE) return false;
        p.setAvailability(Availability.BUSY);
        return true;
    }

    private TechnicianProfile profile(Long id) {
        return users.findById(id)
                .filter(u -> u.getRole().getName() == RoleName.TECHNICIAN)
                .map(User::getTechnicianProfile)
                .orElse(null);
    }
}
