package com.aquasentinel.servicedetectionfuites;

import com.aquasentinel.servicedetectionfuites.messaging.LeakEventPublisher;
import com.aquasentinel.servicedetectionfuites.model.*;
import com.aquasentinel.servicedetectionfuites.repository.*;
import com.aquasentinel.servicedetectionfuites.service.LeakConfirmationService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** Événements publiés quand une fuite est confirmée (sans MongoDB ni RabbitMQ). */
class LeakAlertConfirmedTests {

    private final ObjectMapper json = JsonMapper.builder().findAndAddModules().build();
    private final RabbitTemplate rabbit = mock(RabbitTemplate.class);
    private final LeakDetectionRepository leakRepo = mock(LeakDetectionRepository.class);
    private LeakConfirmationService service;

    @BeforeEach
    void setUp() {
        when(leakRepo.save(any())).thenAnswer(i -> i.getArgument(0));
        service = new LeakConfirmationService(leakRepo, mock(LeakStatusHistoryRepository.class),
                new LeakEventPublisher(rabbit, json));
    }

    private static LeakDetection leak(String id, RiskLevel risk) {
        return LeakDetection.builder().id(id).buildingId(2L).method(DetectionMethod.NIGHT_FLOW)
                .riskLevel(risk).estimatedLossM3Day(4.5).status(DetectionStatus.NEW).build();
    }

    private List<JsonNode> published(String routingKey) throws Exception {
        ArgumentCaptor<Message> messages = ArgumentCaptor.forClass(Message.class);
        verify(rabbit, atLeast(0)).send(eq("aquasentinel.events"), eq(routingKey), messages.capture());
        List<JsonNode> bodies = new ArrayList<>();
        for (Message m : messages.getAllValues()) {
            assertThat(m.getMessageProperties().getContentType()).isEqualTo("application/json");
            bodies.add(json.readTree(m.getBody()));
        }
        return bodies;
    }

    /** Champs et valeurs de event.LeakAlertConfirmed et entity.enums.Priority dans service-interventions. */
    @ParameterizedTest
    @EnumSource(RiskLevel.class)
    void confirmation_publieLeFormatAttenduParInterventions(RiskLevel risk) throws Exception {
        service.confirm(leak("f1", risk), "VERIFICATION_MANUELLE");

        List<JsonNode> alerts = published("leak.alert.confirmed");
        assertThat(alerts).hasSize(1);
        JsonNode alert = alerts.get(0);
        assertThat(alert.fieldNames()).toIterable().containsExactlyInAnyOrder(
                "eventId", "leakDetectionId", "buildingId", "severity", "estimatedLossM3Day");
        assertThat(UUID.fromString(alert.get("eventId").asText())).isNotNull();
        assertThat(alert.get("leakDetectionId").asText()).isEqualTo("f1");
        assertThat(alert.get("buildingId").asLong()).isEqualTo(2);
        assertThat(alert.get("severity").asText()).isEqualTo(risk.name()).isIn("LOW", "MEDIUM", "HIGH", "CRITICAL");
        assertThat(alert.get("estimatedLossM3Day").asDouble()).isEqualTo(4.5);
    }

    @Test
    void confirmation_gardeLeakConfirmedPourFacturation() throws Exception {
        LeakDetection confirmed = service.confirm(leak("f1", RiskLevel.HIGH), "VERIFICATION_MANUELLE");

        assertThat(confirmed.getStatus()).isEqualTo(DetectionStatus.VERIFIED);
        List<JsonNode> events = published("leak.confirmed");
        assertThat(events).hasSize(1);
        assertThat(events.get(0).fieldNames()).toIterable().containsExactlyInAnyOrder(
                "eventId", "eventType", "leakId", "buildingId", "riskLevel", "priority", "slaDeadline",
                "estimatedLossM3Day", "estimatedDailyCostTnd", "probableCause", "reason", "occurredAt");
    }

    @Test
    void memeFuiteConfirmeeDeuxFois_gardeLeMemeEventId() throws Exception {
        LeakDetection leak = leak("f1", RiskLevel.HIGH);
        service.confirm(leak, "AUTO_CRITIQUE_PIC_PERSISTANT");
        service.confirm(leak, "VERIFICATION_MANUELLE");
        service.confirm(leak("f2", RiskLevel.HIGH), "VERIFICATION_MANUELLE");

        List<String> ids = published("leak.alert.confirmed").stream().map(a -> a.get("eventId").asText()).toList();
        assertThat(ids).hasSize(3);
        assertThat(ids.get(1)).isEqualTo(ids.get(0));
        assertThat(ids.get(2)).isNotEqualTo(ids.get(0));
    }

    @Test
    void reparationInefficace_demandeUneNouvelleIntervention() throws Exception {
        LeakDetection leak = leak("f1", RiskLevel.HIGH);
        service.confirm(leak, "VERIFICATION_MANUELLE");
        service.confirm(leak, LeakEventPublisher.REPAIR_FAILED);
        service.confirm(leak, LeakEventPublisher.REPAIR_FAILED);

        assertThat(published("leak.alert.confirmed")).extracting(a -> a.get("eventId").asText())
                .hasSize(3).doesNotHaveDuplicates();
    }
}
