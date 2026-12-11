package com.aquasentinel.serviceconsommation.messaging;

import com.aquasentinel.serviceconsommation.entity.OutboxEvent;
import com.aquasentinel.serviceconsommation.entity.OutboxStatus;
import com.aquasentinel.serviceconsommation.entity.WaterMeasurement;
import com.aquasentinel.serviceconsommation.repository.OutboxEventRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.UUID;

// ecrit l'evenement measurement.recorded dans l'outbox (appele dans la transaction du releve)
@Component
@RequiredArgsConstructor
public class MeasurementOutbox {

    private final OutboxEventRepository outboxRepo;
    private final ObjectMapper objectMapper;

    public OutboxEvent addMeasurementRecorded(WaterMeasurement m, double periodHours) {
        String eventId = UUID.randomUUID().toString();
        MeasurementRecordedEvent event = new MeasurementRecordedEvent(eventId, String.valueOf(m.getId()),
                m.getBuildingId(), m.getMeterRef(), m.getMeasuredAt(),
                m.getConsumptionM3().doubleValue(), periodHours);
        try {
            return outboxRepo.save(OutboxEvent.builder()
                    .eventId(eventId)
                    .routingKey(RabbitConfig.RK_MEASUREMENT_RECORDED)
                    .payload(objectMapper.writeValueAsString(event))
                    .status(OutboxStatus.PENDING)
                    .createdAt(LocalDateTime.now())
                    .build());
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Evénement measurement.recorded impossible à sérialiser", e);
        }
    }
}
