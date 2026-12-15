package messaging;

import entity.EventReceipt;
import entity.MaintenanceRequest;
import entity.enums.MaintenanceStatus;
import event.TechnicianUnavailable;
import exception.BusinessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import repository.EventReceiptRepository;
import repository.MaintenanceRequestRepository;
import repository.TechnicianAssignmentRepository;
import service.TechnicianUnavailableProcessor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Component
public class TechnicianUnavailableListener {
    public static final String ROUTING_KEY=RabbitMqConfig.TECHNICIAN_UNAVAILABLE_ROUTING_KEY;
    public static final String ROUTING_KEY_OUT=RabbitMqConfig.INTERVENTION_REASSIGNED_ROUTING_KEY;
    private static final String CONSUMER="technician-unavailable";
    private static final Logger log=LoggerFactory.getLogger(TechnicianUnavailableListener.class);
    private final EventReceiptRepository receipts;
    private final TechnicianAssignmentRepository assignments;
    private final TechnicianUnavailableProcessor processor;

    public TechnicianUnavailableListener(EventReceiptRepository receipts, TechnicianAssignmentRepository assignments,
                                         TechnicianUnavailableProcessor processor) {
        this.receipts=receipts; this.assignments=assignments; this.processor=processor;
    }

    @RabbitListener(queues=RabbitMqConfig.TECHNICIAN_UNAVAILABLE_QUEUE)
    public void consume(TechnicianUnavailable event) {
        String eventId=event.eventId().toString();
        if (receipts.existsByEventIdAndConsumer(eventId, CONSUMER)) {
            log.info("Technicien indisponible déjà traité, eventId={}", eventId); return;
        }
        List<MaintenanceRequest> candidates=new ArrayList<>(assignments.findRequestsForTechnician(
                event.technicianId(), List.of(MaintenanceStatus.ASSIGNED, MaintenanceStatus.IN_PROGRESS)));
        candidates.removeIf(request -> request.getStatus()!=MaintenanceStatus.IN_PROGRESS
                && (request.getScheduledDate()==null || request.getScheduledDate().isBefore(event.unavailableFrom())
                || (event.unavailableUntil()!=null && request.getScheduledDate().isAfter(event.unavailableUntil()))));
        candidates.sort(Comparator.comparingInt((MaintenanceRequest r) -> priorityRank(r.getPriority())).reversed()
                .thenComparing(MaintenanceRequest::getScheduledDate, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(MaintenanceRequest::getId, Comparator.nullsLast(Comparator.naturalOrder())));
        for (MaintenanceRequest candidate : candidates) {
            try {
                processor.process(candidate.getId(), event);
            } catch (BusinessException ex) {
                if (ex.getStatus()==HttpStatus.SERVICE_UNAVAILABLE || ex.getStatus().is5xxServerError()) throw ex;
                log.warn("Événement technicien ignoré pour intervention {} : {}", candidate.getId(), ex.getMessage());
            } catch (Exception ex) {
                log.error("Échec de réaffectation pour intervention {}; traitement des suivantes", candidate.getId(), ex);
            }
        }
        receipts.save(new EventReceipt(eventId, CONSUMER));
    }

    private int priorityRank(entity.enums.Priority priority) {
        return switch (priority) { case CRITICAL -> 4; case HIGH -> 3; case MEDIUM -> 2; case LOW -> 1; };
    }
}
