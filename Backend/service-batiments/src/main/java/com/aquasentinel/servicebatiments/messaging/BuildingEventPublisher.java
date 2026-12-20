package com.aquasentinel.servicebatiments.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

// Async 1 : building.updated part seulement si la transaction est validee
// (pas d'evenement pour une modification annulee). Consommateurs : Water, Leak Detection, Billing.
@Component
public class BuildingEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(BuildingEventPublisher.class);

    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;

    public BuildingEventPublisher(RabbitTemplate rabbitTemplate, ObjectMapper objectMapper) {
        this.rabbitTemplate = rabbitTemplate;
        this.objectMapper = objectMapper;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onBuildingUpdated(BuildingUpdatedEvent event) {
        try {
            byte[] body = objectMapper.writeValueAsBytes(event);
            MessageProperties props = new MessageProperties();
            props.setContentType(MessageProperties.CONTENT_TYPE_JSON);
            props.setContentEncoding("UTF-8");
            props.setMessageId(event.eventId());
            rabbitTemplate.send(BuildingRabbitConfig.EXCHANGE, BuildingRabbitConfig.RK_BUILDING_UPDATED, new Message(body, props));
            log.info("[EVENT] building.updated publié : {} bâtiment {} ({})", event.change(), event.buildingId(), event.status());
        } catch (Exception e) {
            log.error("[EVENT] publication de building.updated impossible pour le bâtiment {}", event.buildingId(), e);
        }
    }
}
