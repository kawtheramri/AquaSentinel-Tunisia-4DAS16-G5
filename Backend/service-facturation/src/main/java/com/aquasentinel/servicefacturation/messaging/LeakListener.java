package com.aquasentinel.servicefacturation.messaging;

import com.aquasentinel.servicefacturation.config.RabbitConfig;
import com.aquasentinel.servicefacturation.service.LeakEventService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
public class LeakListener {

    private final ObjectMapper objectMapper;
    private final LeakEventService service;

    public LeakListener(ObjectMapper objectMapper, LeakEventService service) {
        this.objectMapper = objectMapper;
        this.service = service;
    }

    @RabbitListener(queues = RabbitConfig.Q_LEAK_CONFIRMED)
    public void onConfirmed(Message message) throws IOException {
        service.confirmed(objectMapper.readValue(message.getBody(), LeakConfirmedEvent.class));
    }

    @RabbitListener(queues = RabbitConfig.Q_LEAK_RESOLVED)
    public void onResolved(Message message) throws IOException {
        service.resolved(objectMapper.readValue(message.getBody(), LeakResolvedEvent.class));
    }
}
