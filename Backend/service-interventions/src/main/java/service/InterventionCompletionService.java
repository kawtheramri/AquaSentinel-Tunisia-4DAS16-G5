package service;

import dto.CompleteInterventionDTO;
import dto.MaintenanceRequestResponseDTO;
import entity.InterventionReport;
import entity.MaintenanceRequest;
import entity.PartUsage;
import entity.StatusHistory;
import entity.enums.MaintenanceStatus;
import entity.enums.Priority;
import entity.enums.ReservationStatus;
import event.InterventionCompleted;
import event.MaintenanceStatusChanged;
import exception.BusinessException;
import exception.ResourceNotFoundException;
import messaging.RabbitEventPublisher;
import messaging.RabbitMqConfig;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import repository.MaintenanceRequestRepository;
import service.InterventionMetrics;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class InterventionCompletionService {
    private final MaintenanceRequestRepository requests;
    private final MaintenanceRequestService maintenanceService;
    private final RabbitEventPublisher publisher;
    private final InterventionMetrics metrics;
    public InterventionCompletionService(MaintenanceRequestRepository requests, MaintenanceRequestService maintenanceService,
            RabbitEventPublisher publisher, InterventionMetrics metrics) {
        this.requests=requests; this.maintenanceService=maintenanceService; this.publisher=publisher; this.metrics=metrics;
    }

    @Transactional(noRollbackFor=BusinessException.class)
    public MaintenanceRequestResponseDTO complete(Long id, CompleteInterventionDTO dto) {
        MaintenanceRequest request=requests.findById(id).orElseThrow(() -> new ResourceNotFoundException("MaintenanceRequest " + id + " introuvable"));
        if (request.getStatus()!=MaintenanceStatus.IN_PROGRESS)
            throw new BusinessException(HttpStatus.CONFLICT, "Seules les interventions IN_PROGRESS peuvent être clôturées");
        MaintenanceStatus old=request.getStatus();
        LocalDateTime completedAt=LocalDateTime.now();
        request.setStatus(MaintenanceStatus.COMPLETED); request.setCompletedAt(completedAt);
        if (dto.laborCost()!=null) request.setLaborCost(dto.laborCost());
        BigDecimal partsCost=BigDecimal.ZERO;
        List<PartUsage> consumed=request.getParts().stream().filter(p -> p.getReservationStatus()==ReservationStatus.RESERVED).toList();
        for (PartUsage part : consumed) {
            part.setReservationStatus(ReservationStatus.CONSUMED);
            if (part.getUnitPrice()!=null && part.getQuantity()!=null)
                partsCost=partsCost.add(part.getUnitPrice().multiply(BigDecimal.valueOf(part.getQuantity())));
        }
        request.setPartsCost(partsCost);
        InterventionReport report=new InterventionReport(); report.setSummary("Résultat: " + dto.result().name());
        report.setWorkDone(dto.notes()); report.setDurationHours(dto.actualDurationHours()); report.setWrittenAt(completedAt);
        report.setMaintenanceRequest(request); request.setReport(report);
        appendHistory(request, old, MaintenanceStatus.COMPLETED, "Clôture: " + dto.result().name());
        requests.save(request);
        metrics.interventionCompleted(dto.result());

        InterventionCompleted event=new InterventionCompleted(UUID.randomUUID(), request.getId(), request.getLeakDetectionId(),
                request.getBuildingId(), dto.result().name(), consumed.stream()
                .map(p -> new InterventionCompleted.ConsumedPart(p.getPartReference(), p.getQuantity())).toList(), completedAt);
        publisher.publish("intervention.completed", event);
        publisher.publishWithoutTypeId(
                RabbitMqConfig.MAINTENANCE_STATUS_CHANGED_ROUTING_KEY,
                new MaintenanceStatusChanged(
                        UUID.randomUUID().toString(),
                        request.getId(),
                        old.name(),
                        MaintenanceStatus.COMPLETED.name(),
                        completedAt,
                        consumed.stream()
                                .map(p -> new MaintenanceStatusChanged.PartUsage(p.getPartReference(), p.getQuantity()))
                                .toList()));
        if (dto.result()==CompleteInterventionDTO.Result.FAILED) createFollowUp(request);
        return maintenanceService.getById(id);
    }

    @Transactional(noRollbackFor=BusinessException.class)
    public MaintenanceRequestResponseDTO cancel(Long id, String reason) {
        MaintenanceRequest request=requests.findById(id).orElseThrow(() -> new ResourceNotFoundException("MaintenanceRequest " + id + " introuvable"));
        if (request.getStatus()==MaintenanceStatus.COMPLETED || request.getStatus()==MaintenanceStatus.CANCELLED)
            throw new BusinessException(HttpStatus.CONFLICT, "Impossible d'annuler une intervention " + request.getStatus().name());
        MaintenanceStatus old=request.getStatus();
        LocalDateTime changedAt=LocalDateTime.now();
        request.setStatus(MaintenanceStatus.CANCELLED);
        String description=(reason!=null && !reason.isBlank()) ? "Annulation: " + reason.trim() : "Annulation";
        appendHistory(request, old, MaintenanceStatus.CANCELLED, description);
        requests.save(request);
        publisher.publishWithoutTypeId(
                RabbitMqConfig.MAINTENANCE_STATUS_CHANGED_ROUTING_KEY,
                new MaintenanceStatusChanged(
                        UUID.randomUUID().toString(),
                        request.getId(),
                        old.name(),
                        MaintenanceStatus.CANCELLED.name(),
                        changedAt,
                        List.of()));
        return maintenanceService.getById(id);
    }

    private void createFollowUp(MaintenanceRequest original) {
        MaintenanceRequest followUp=new MaintenanceRequest(); followUp.setBuildingId(original.getBuildingId());
        followUp.setLeakDetectionId(original.getLeakDetectionId()); followUp.setPriority(raise(original.getPriority()));
        followUp.setScheduledDate(LocalDate.now().plusDays(slaDays(followUp.getPriority()))); followUp.setStatus(MaintenanceStatus.OPEN);
        StatusHistory history=new StatusHistory(); history.setOldStatus(null); history.setNewStatus(MaintenanceStatus.OPEN);
        history.setChangedAt(LocalDateTime.now()); history.setDescription("Suivi de l'intervention #" + original.getId());
        history.setMaintenanceRequest(followUp); followUp.getHistory().add(history); requests.save(followUp);
    }
    private void appendHistory(MaintenanceRequest request, MaintenanceStatus oldStatus, MaintenanceStatus next, String description) {
        StatusHistory history=new StatusHistory(); history.setOldStatus(oldStatus); history.setNewStatus(next);
        history.setChangedAt(LocalDateTime.now()); history.setDescription(description); history.setMaintenanceRequest(request); request.getHistory().add(history);
    }
    private Priority raise(Priority p) { return switch (p) { case LOW -> Priority.MEDIUM; case MEDIUM -> Priority.HIGH; case HIGH, CRITICAL -> Priority.CRITICAL; }; }
    private int slaDays(Priority p) { return switch (p) { case CRITICAL -> 0; case HIGH -> 1; case MEDIUM -> 3; case LOW -> 7; }; }
}
