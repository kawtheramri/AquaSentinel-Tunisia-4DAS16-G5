package com.aquasentinel.serviceconsommation.messaging;

import com.aquasentinel.serviceconsommation.entity.OutboxEvent;
import com.aquasentinel.serviceconsommation.entity.OutboxStatus;
import com.aquasentinel.serviceconsommation.repository.OutboxEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

// toutes les 5 s : envoie les evenements PENDING et attend la confirmation du broker
@Slf4j
@Component
@RequiredArgsConstructor
public class OutboxRelay {

    private static final int MAX_ATTEMPTS = 5;

    private final OutboxEventRepository outboxRepo;
    private final RabbitTemplate rabbitTemplate;

    @Scheduled(fixedDelay = 5000)
    public void publishPending() {
        for (OutboxEvent e : outboxRepo.findTop20ByStatusOrderByIdAsc(OutboxStatus.PENDING)) {
            try {
                send(e);
                e.setStatus(OutboxStatus.SENT);
                e.setSentAt(LocalDateTime.now());
                log.info("[A1] {} publié (eventId {})", e.getRoutingKey(), e.getEventId());
            } catch (AmqpConnectException ex) {
                // RabbitMQ arrete : on garde l'evenement PENDING, nouvel essai au prochain passage
                log.warn("[A1] RabbitMQ injoignable, {} reste en attente", e.getEventId());
                return;
            } catch (Exception ex) {
                e.setAttempts(e.getAttempts() + 1);
                e.setLastError(ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage());
                if (e.getAttempts() >= MAX_ATTEMPTS) {
                    e.setStatus(OutboxStatus.FAILED);
                }
                log.warn("[A1] échec d'envoi de {} (tentative {}) : {}", e.getEventId(), e.getAttempts(), e.getLastError());
            }
            outboxRepo.save(e);
        }
    }

    private void send(OutboxEvent e) {
        MessageProperties props = new MessageProperties();
        props.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        props.setContentEncoding("UTF-8");
        props.setMessageId(e.getEventId());
        Message message = new Message(e.getPayload().getBytes(StandardCharsets.UTF_8), props);
        rabbitTemplate.invoke(ops -> {
            ops.send(RabbitConfig.EXCHANGE, e.getRoutingKey(), message);
            ops.waitForConfirmsOrDie(5000);   // exception si le broker ne confirme pas
            return true;
        });
    }
}
