package messaging;

import event.LeakAlertConfirmed;
import entity.EventReceipt;
import exception.BusinessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import repository.EventReceiptRepository;
import service.MaintenanceWorkflowService;

@Component
public class LeakAlertConfirmedListener {
    private static final Logger log=LoggerFactory.getLogger(LeakAlertConfirmedListener.class);
    private static final String CONSUMER="leak-alert-confirmed";
    private final EventReceiptRepository receipts;
    private final MaintenanceWorkflowService workflow;
    public LeakAlertConfirmedListener(EventReceiptRepository receipts, MaintenanceWorkflowService workflow) { this.receipts=receipts; this.workflow=workflow; }

    @RabbitListener(queues=RabbitMqConfig.LEAK_QUEUE)
    @Transactional(noRollbackFor=BusinessException.class)
    public void consume(LeakAlertConfirmed event) {
        String eventId=event.eventId().toString();
        if (receipts.existsByEventIdAndConsumer(eventId, CONSUMER)) { log.info("Événement fuite déjà consommé: {}", eventId); return; }
        try { workflow.fromConfirmedEvent(event); }
        catch (BusinessException ex) {
            if (ex.getStatus()==HttpStatus.SERVICE_UNAVAILABLE || ex.getStatus().is5xxServerError()) throw ex;
            log.warn("Événement métier rejeté sans nouvelle tentative eventId={} status={} message={}", eventId, ex.getStatus(), ex.getMessage());
        }
        receipts.save(new EventReceipt(eventId, CONSUMER));
    }
}
