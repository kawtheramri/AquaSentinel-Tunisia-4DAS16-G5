package messaging;

import dto.ReservePartsDTO;
import entity.EventReceipt;
import entity.MaintenanceRequest;
import entity.PartUsage;
import entity.enums.MaintenanceStatus;
import entity.enums.ReservationStatus;
import event.InterventionReadyToStart;
import event.PartRestocked;
import exception.BusinessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import repository.EventReceiptRepository;
import repository.MaintenanceRequestRepository;
import service.MaintenanceRequestService;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Component
public class PartRestockedListener {
    private static final Logger log=LoggerFactory.getLogger(PartRestockedListener.class);
    private static final String CONSUMER="part-restocked";
    private final EventReceiptRepository receipts;
    private final MaintenanceRequestRepository requests;
    private final MaintenanceRequestService maintenanceService;
    private final RabbitEventPublisher publisher;
    public PartRestockedListener(EventReceiptRepository receipts, MaintenanceRequestRepository requests,
            MaintenanceRequestService maintenanceService, RabbitEventPublisher publisher) {
        this.receipts=receipts; this.requests=requests; this.maintenanceService=maintenanceService; this.publisher=publisher;
    }

    @RabbitListener(queues=RabbitMqConfig.PART_QUEUE)
    @Transactional(noRollbackFor=BusinessException.class)
    public void consume(PartRestocked event) {
        String eventId=event.eventId().toString();
        if (receipts.existsByEventIdAndConsumer(eventId, CONSUMER)) { log.info("Événement réapprovisionnement déjà consommé: {}", eventId); return; }
        int remaining=event.availableQuantity()==null ? 0 : Math.max(0,event.availableQuantity());
        List<MaintenanceRequest> candidates=requests.findDistinctByStatusAndParts_PartReferenceAndParts_ReservationStatus(
                MaintenanceStatus.WAITING_PART, event.partReference(), ReservationStatus.PENDING);
        candidates.sort(java.util.Comparator.comparingInt((MaintenanceRequest r) -> priorityRank(r.getPriority())).reversed()
                .thenComparing(MaintenanceRequest::getCreatedAt, java.util.Comparator.nullsFirst(java.util.Comparator.naturalOrder()))
                .thenComparing(MaintenanceRequest::getId));
        for (MaintenanceRequest request : candidates) {
            List<PartUsage> pending=request.getParts().stream().filter(p -> p.getReservationStatus()==ReservationStatus.PENDING).toList();
            if (pending.isEmpty()) continue;
            int eventPartQuantity=pending.stream().filter(p -> event.partReference().equals(p.getPartReference())).mapToInt(PartUsage::getQuantity).sum();
            if (eventPartQuantity==0 || eventPartQuantity>remaining) continue;
            ReservePartsDTO body=new ReservePartsDTO(pending.stream().map(p -> new ReservePartsDTO.Item(p.getPartReference(),p.getQuantity())).toList());
            try {
                maintenanceService.reserveParts(request.getId(), body);
                remaining-=eventPartQuantity;
                MaintenanceRequest refreshed=requests.findById(request.getId()).orElse(request);
                List<Long> technicianIds=refreshed.getAssignments().stream().filter(a -> a.getUnassignedAt()==null)
                        .map(a -> a.getTechnicianId()).filter(java.util.Objects::nonNull).toList();
                appendHistory(refreshed, "Pièces disponibles: " + event.partReference());
                if (!technicianIds.isEmpty() && refreshed.getStatus()==MaintenanceStatus.ASSIGNED) {
                    publisher.publish("intervention.ready", new InterventionReadyToStart(UUID.randomUUID(), refreshed.getId(), technicianIds,
                            refreshed.getScheduledDate()==null ? LocalDate.now() : refreshed.getScheduledDate()));
                }
                requests.save(refreshed);
            } catch (BusinessException ex) {
                if (ex.getStatus()==HttpStatus.SERVICE_UNAVAILABLE || ex.getStatus().is5xxServerError()) throw ex;
                log.info("Réservation différée pour intervention {}: {}", request.getId(), ex.getMessage());
            }
        }
        receipts.save(new EventReceipt(eventId, CONSUMER));
    }
    private void appendHistory(MaintenanceRequest request, String description) {
        entity.StatusHistory history=new entity.StatusHistory(); history.setOldStatus(request.getStatus()); history.setNewStatus(request.getStatus());
        history.setChangedAt(java.time.LocalDateTime.now()); history.setDescription(description); history.setMaintenanceRequest(request); request.getHistory().add(history);
    }
    private int priorityRank(entity.enums.Priority priority) {
        return switch (priority) { case CRITICAL -> 4; case HIGH -> 3; case MEDIUM -> 2; case LOW -> 1; };
    }
}
