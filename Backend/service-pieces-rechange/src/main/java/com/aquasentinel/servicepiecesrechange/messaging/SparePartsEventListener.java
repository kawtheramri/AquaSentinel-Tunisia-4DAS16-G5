package com.aquasentinel.servicepiecesrechange.messaging;

import com.aquasentinel.servicepiecesrechange.service.SparePartsOrchestrationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
@ConditionalOnProperty(name = "app.messaging.enabled", havingValue = "true")
public class SparePartsEventListener {

    private final SparePartsOrchestrationService orchestrationService;

    @RabbitListener(queues = MessagingConstants.Q_LEAK_DETECTED)
    public void onLeakDetected(LeakDetectedEvent event) {
        log.info("Event leak.detected recu: {}", event);
        orchestrationService.handleLeakDetected(event);
    }

    @RabbitListener(queues = MessagingConstants.Q_MAINTENANCE_STATUS)
    public void onMaintenanceStatusChanged(MaintenanceStatusChangedEvent event) {
        log.info("Event maintenance.status.changed recu: {}", event);
        orchestrationService.handleMaintenanceStatusChanged(event);
    }
}
