package service;

import entity.MaintenanceRequest;
import entity.StatusHistory;
import entity.TechnicianAssignment;
import entity.enums.MaintenanceStatus;
import entity.enums.Priority;
import event.InterventionReassigned;
import exception.BusinessException;
import messaging.RabbitEventPublisher;
import messaging.RabbitMqConfig;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import repository.MaintenanceRequestRepository;
import repository.TechnicianAssignmentRepository;

import java.time.LocalDateTime;
import java.util.UUID;

@Service
public class TechnicianUnavailableProcessor {
    private final MaintenanceRequestRepository requests;
    private final MaintenanceRequestService maintenanceService;
    private final RabbitEventPublisher publisher;

    public TechnicianUnavailableProcessor(MaintenanceRequestRepository requests,
                                         MaintenanceRequestService maintenanceService, RabbitEventPublisher publisher) {
        this.requests=requests; this.maintenanceService=maintenanceService; this.publisher=publisher;
    }

    @Transactional
    public void process(Long requestId, event.TechnicianUnavailable event) {
        MaintenanceRequest request=requests.findById(requestId).orElse(null);
        if (request==null) return;
        if (request.getStatus()==MaintenanceStatus.IN_PROGRESS) {
            request.setToReassign(true);
            appendHistory(request, MaintenanceStatus.IN_PROGRESS, MaintenanceStatus.IN_PROGRESS,
                    "Technicien " + event.technicianId() + " indisponible (" + event.reason() + ") : intervention en cours, attention requise");
            requests.save(request);
            publish(request, event.technicianId(), null, InterventionReassigned.Outcome.NEEDS_ATTENTION, false);
            return;
        }
        if (request.getStatus()!=MaintenanceStatus.ASSIGNED || request.getScheduledDate()==null
                || request.getScheduledDate().isBefore(event.unavailableFrom())
                || (event.unavailableUntil()!=null && request.getScheduledDate().isAfter(event.unavailableUntil()))) return;

        for (TechnicianAssignment assignment : request.getAssignments()) {
            if (event.technicianId().equals(assignment.getTechnicianId()) && assignment.getUnassignedAt()==null) {
                assignment.setUnassignedAt(LocalDateTime.now());
                assignment.setReason(event.reason().name());
            }
        }
        request.setStatus(MaintenanceStatus.OPEN);
        appendHistory(request, MaintenanceStatus.ASSIGNED, MaintenanceStatus.OPEN,
                "Réaffectation : technicien " + event.technicianId() + " indisponible (" + event.reason() + ")");
        requests.save(request);
        try {
            maintenanceService.assign(requestId, event.technicianId());
            request.setEscalated(false);
            publish(request, event.technicianId(), request.getAssignments().stream()
                    .filter(a -> a.getUnassignedAt()==null).map(TechnicianAssignment::getTechnicianId).findFirst().orElse(null),
                    InterventionReassigned.Outcome.REASSIGNED, false);
        } catch (BusinessException ex) {
            if (ex.getStatus()==HttpStatus.SERVICE_UNAVAILABLE || ex.getStatus().is5xxServerError()) throw ex;
            request.setStatus(MaintenanceStatus.OPEN); request.setToReassign(true);
            request.setEscalated(request.getPriority()==Priority.HIGH || request.getPriority()==Priority.CRITICAL);
            appendHistory(request, MaintenanceStatus.OPEN, MaintenanceStatus.OPEN,
                    "Aucune réaffectation possible : technicien " + event.technicianId() + " indisponible (" + event.reason() + ")");
            requests.save(request);
            publish(request, event.technicianId(), null, InterventionReassigned.Outcome.UNASSIGNED, request.isEscalated());
        }
    }

    private void appendHistory(MaintenanceRequest request, MaintenanceStatus oldStatus, MaintenanceStatus newStatus, String description) {
        StatusHistory history=new StatusHistory(); history.setOldStatus(oldStatus); history.setNewStatus(newStatus);
        history.setChangedAt(LocalDateTime.now()); history.setDescription(description); history.setMaintenanceRequest(request);
        request.getHistory().add(history);
    }

    private void publish(MaintenanceRequest request, Long from, Long to, InterventionReassigned.Outcome outcome, boolean escalated) {
        publisher.publish(RabbitMqConfig.INTERVENTION_REASSIGNED_ROUTING_KEY,
                new InterventionReassigned(UUID.randomUUID(), request.getId(), from, to, request.getPriority(),
                        request.getScheduledDate(), outcome, escalated));
    }
}
