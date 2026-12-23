package com.aquasentinel.servicefacturation.messaging;

import com.aquasentinel.servicefacturation.config.RabbitConfig;
import com.aquasentinel.servicefacturation.service.QuotaMonitoringService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
public class MeasurementListener {

    private final ObjectMapper objectMapper;
    private final QuotaMonitoringService service;

    public MeasurementListener(ObjectMapper objectMapper, QuotaMonitoringService service) {
        this.objectMapper = objectMapper;
        this.service = service;
    }

    @RabbitListener(queues = RabbitConfig.Q_MEASUREMENTS)
    public void onMeasurement(Message message) throws IOException {
        service.check(objectMapper.readValue(message.getBody(), MeasurementRecordedEvent.class));
    }
}
