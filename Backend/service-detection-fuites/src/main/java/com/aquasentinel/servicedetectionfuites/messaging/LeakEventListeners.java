package com.aquasentinel.servicedetectionfuites.messaging;

import com.aquasentinel.servicedetectionfuites.service.RealTimeDetectionService;
import com.aquasentinel.servicedetectionfuites.service.RepairVerificationService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

@Slf4j
@Component
@RequiredArgsConstructor
public class LeakEventListeners {

    private final ObjectMapper objectMapper;
    private final RealTimeDetectionService detectionService;
    private final RepairVerificationService repairService;

    /** A1 : chaque nouveau relevé de Water Consumption. */
    @RabbitListener(queues = RabbitConfig.Q_MEASUREMENTS)
    public void onMeasurementRecorded(Message message) {
        String body = new String(message.getBody(), StandardCharsets.UTF_8);
        try {
            Events.MeasurementRecordedEvent e = objectMapper.readValue(body, Events.MeasurementRecordedEvent.class);
            log.info("[A1] measurement.recorded reçu (bâtiment {}) -> {}", e.buildingId(), detectionService.handle(e));
        } catch (Exception ex) {
            log.error("[A1] message rejeté : {}", body, ex);
        }
    }

    /** A3 : une intervention déclarée terminée par Maintenance. */
    @RabbitListener(queues = RabbitConfig.Q_INTERVENTIONS)
    public void onInterventionCompleted(Message message) {
        String body = new String(message.getBody(), StandardCharsets.UTF_8);
        try {
            Events.InterventionCompletedEvent e = objectMapper.readValue(body, Events.InterventionCompletedEvent.class);
            log.info("[A3] intervention.completed reçu (intervention {}) -> {}", e.interventionId(), repairService.onInterventionCompleted(e));
        } catch (Exception ex) {
            log.error("[A3] message rejeté : {}", body, ex);
        }
    }
}
