package com.aquasentinel.servicebatiments.messaging;

import com.aquasentinel.servicebatiments.lifecycle.BuildingLifecycleService;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

// Async 2 : un compte gestionnaire desactive dans User -> ses batiments passent a TO_ASSIGN
@Component
public class UserDeactivatedListener {

    private static final Logger log = LoggerFactory.getLogger(UserDeactivatedListener.class);

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record UserDeactivatedEvent(String eventId, Long userId) {}

    private final ObjectMapper objectMapper;
    private final BuildingLifecycleService service;

    public UserDeactivatedListener(ObjectMapper objectMapper, BuildingLifecycleService service) {
        this.objectMapper = objectMapper;
        this.service = service;
    }

    @RabbitListener(queues = BuildingRabbitConfig.Q_USER_DEACTIVATED)
    public void onUserDeactivated(Message message) {
        String body = new String(message.getBody(), StandardCharsets.UTF_8);
        UserDeactivatedEvent e;
        try {
            e = objectMapper.readValue(body, UserDeactivatedEvent.class);
        } catch (Exception ex) {
            throw new AmqpRejectAndDontRequeueException("Message illisible : " + body);
        }
        if (e.userId() == null) {
            throw new AmqpRejectAndDontRequeueException("userId manquant : " + body);
        }
        String eventId = e.eventId() != null ? e.eventId() : "user.deactivated:" + e.userId();
        // une erreur ici (base indisponible...) -> 3 tentatives puis DLQ
        log.info("[A2] user.deactivated reçu (utilisateur {}) -> {}", e.userId(), service.onManagerDeactivated(eventId, e.userId()));
    }
}
