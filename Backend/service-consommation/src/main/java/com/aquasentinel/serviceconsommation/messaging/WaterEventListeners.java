package com.aquasentinel.serviceconsommation.messaging;

import com.aquasentinel.serviceconsommation.service.BuildingEventService;
import com.aquasentinel.serviceconsommation.service.LeakLossService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

// message illisible, incomplet ou erreur de traitement : 3 tentatives puis water.dlq
@Slf4j
@Component
@RequiredArgsConstructor
public class WaterEventListeners {

    private final ObjectMapper objectMapper;
    private final BuildingEventService buildingEventService;
    private final LeakLossService leakLossService;

    @RabbitListener(queues = RabbitConfig.Q_BUILDING_UPDATED)
    public void onBuildingUpdated(Message message) {
        BuildingUpdatedEvent e = read(message, BuildingUpdatedEvent.class);
        if (e.eventId() == null || e.buildingId() == null || e.change() == null || e.occurredAt() == null) {
            throw new AmqpRejectAndDontRequeueException("building.updated incomplet : " + e);
        }
        log.info("[A2] building.updated reçu (bâtiment {}, {}) -> {}", e.buildingId(), e.change(),
                buildingEventService.handle(e));
    }

    @RabbitListener(queues = RabbitConfig.Q_LEAK_RESOLVED)
    public void onLeakResolved(Message message) {
        LeakResolvedEvent e = read(message, LeakResolvedEvent.class);
        if (e.eventId() == null || e.leakId() == null || e.buildingId() == null || e.leakDurationDays() == null
                || e.waterSavedM3PerMonth() == null || e.occurredAt() == null) {
            throw new AmqpRejectAndDontRequeueException("leak.resolved incomplet : " + e);
        }
        log.info("[A3] leak.resolved reçu (fuite {}) -> {}", e.leakId(), leakLossService.handle(e));
    }

    private <T> T read(Message message, Class<T> type) {
        String body = new String(message.getBody(), StandardCharsets.UTF_8);
        try {
            return objectMapper.readValue(body, type);
        } catch (Exception ex) {
            throw new AmqpRejectAndDontRequeueException("Message illisible : " + body);
        }
    }
}
