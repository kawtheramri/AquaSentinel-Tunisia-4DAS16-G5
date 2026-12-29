package com.example.userservice.messaging;

import com.example.userservice.monitoring.UserMetrics;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Publie les événements seulement APRÈS le commit de la transaction :
 * si la désactivation échoue (rollback), aucun message n'est envoyé.
 * Le corps est du JSON brut (sans en-tête de type Java) pour rester lisible par tous les services.
 */
@Component
public class UserEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(UserEventPublisher.class);

    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;
    private final UserMetrics metrics;

    public UserEventPublisher(RabbitTemplate rabbitTemplate, ObjectMapper objectMapper, UserMetrics metrics) {
        this.rabbitTemplate = rabbitTemplate;
        this.objectMapper = objectMapper;
        this.metrics = metrics;
    }

    // A1
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onUserDeactivated(UserEvents.UserDeactivated event) {
        send(UserRabbitConfig.RK_USER_DEACTIVATED, event.eventId(), event);
        log.info("[A1] user.deactivated publié : utilisateur {} ({})", event.userId(), event.role());
    }

    // A2
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onTechnicianUnavailable(UserEvents.TechnicianUnavailable event) {
        send(UserRabbitConfig.RK_TECHNICIAN_UNAVAILABLE, event.eventId(), event);
        log.info("[A2] user.technician.unavailable publié : technicien {} ({}, du {} au {})",
                event.technicianId(), event.reason(), event.unavailableFrom(), event.unavailableUntil());
    }

    private void send(String routingKey, String eventId, Object payload) {
        try {
            MessageProperties props = new MessageProperties();
            props.setContentType(MessageProperties.CONTENT_TYPE_JSON);
            props.setContentEncoding("UTF-8");
            props.setMessageId(eventId);
            rabbitTemplate.send(UserRabbitConfig.EXCHANGE, routingKey,
                    new Message(objectMapper.writeValueAsBytes(payload), props));
            metrics.eventPublished(routingKey);
        } catch (Exception e) {
            // La donnée est déjà enregistrée : on journalise sans faire échouer la requête HTTP.
            log.error("[EVENT] publication de {} impossible (eventId={})", routingKey, eventId, e);
        }
    }
}
