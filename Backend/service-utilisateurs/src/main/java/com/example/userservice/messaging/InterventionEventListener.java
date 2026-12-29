package com.example.userservice.messaging;

import com.example.userservice.monitoring.UserMetrics;
import com.example.userservice.service.TechnicianWorkloadSync;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/**
 * A3 – consomme les événements du service Maintenance et met à jour automatiquement
 * la disponibilité des techniciens :
 *  - intervention.ready      -> techniciens affectés : BUSY
 *  - intervention.reassigned -> nouveau technicien : BUSY ; ancien : AVAILABLE s'il n'a plus de travail
 *  - intervention.completed  -> techniciens : +1 intervention terminée, AVAILABLE s'ils n'ont plus de travail
 * Message illisible -> DLQ directement ; erreur technique -> 3 tentatives puis DLQ.
 */
@Component
public class InterventionEventListener {

    private static final Logger log = LoggerFactory.getLogger(InterventionEventListener.class);

    private final ObjectMapper objectMapper;
    private final TechnicianWorkloadSync sync;
    private final UserMetrics metrics;

    public InterventionEventListener(ObjectMapper objectMapper, TechnicianWorkloadSync sync, UserMetrics metrics) {
        this.metrics = metrics;
        this.objectMapper = objectMapper;
        this.sync = sync;
    }

    @RabbitListener(queues = UserRabbitConfig.Q_INTERVENTION_EVENTS)
    public void onInterventionEvent(Message message) {
        String routingKey = message.getMessageProperties().getReceivedRoutingKey();
        if (routingKey == null) routingKey = "";
        String body = new String(message.getBody(), StandardCharsets.UTF_8);
        JsonNode event;
        try {
            event = objectMapper.readTree(body);
        } catch (Exception e) {
            throw new AmqpRejectAndDontRequeueException("Message illisible : " + body);
        }
        if (event == null || !event.hasNonNull("maintenanceRequestId")) {
            throw new AmqpRejectAndDontRequeueException("maintenanceRequestId manquant : " + body);
        }
        String eventId = event.hasNonNull("eventId") ? event.get("eventId").asText()
                : routingKey + ":" + event.get("maintenanceRequestId").asText();

        String result = switch (routingKey) {
            case UserRabbitConfig.RK_INTERVENTION_READY -> sync.onInterventionReady(eventId, event);
            case UserRabbitConfig.RK_INTERVENTION_REASSIGNED -> sync.onInterventionReassigned(eventId, event);
            case UserRabbitConfig.RK_INTERVENTION_COMPLETED -> sync.onInterventionCompleted(eventId, event);
            default -> "clé ignorée";
        };
        metrics.eventConsumed(routingKey);
        log.info("[A3] {} reçu (intervention {}) -> {}", routingKey, event.get("maintenanceRequestId").asText(), result);
    }
}
