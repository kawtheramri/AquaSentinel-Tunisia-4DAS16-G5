package com.aquasentinel.servicedetectionfuites.messaging;

import com.aquasentinel.servicedetectionfuites.model.DetectionMethod;
import com.aquasentinel.servicedetectionfuites.model.LeakDetection;
import com.aquasentinel.servicedetectionfuites.model.RiskLevel;
import com.aquasentinel.servicedetectionfuites.service.SlaPolicy;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class LeakEventPublisher {

    /** Motif de confirmation après une réparation qui n'a pas marché. */
    public static final String REPAIR_FAILED = "REPARATION_INEFFICACE";

    private static final double WATER_PRICE_TND = 1.5;

    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;

    public void publishDetected(LeakDetection l, String rule) {
        publish("leak.detected", new Events.LeakDetectedEvent(
                UUID.randomUUID().toString(), "leak.detected", l.getId(), l.getBuildingId(),
                rule, rule, name(l.getRiskLevel()), l.getMeasuredValue(), l.getExpectedValue(),
                l.getEstimatedLossM3Day(), l.getDetectedAt(), LocalDateTime.now()));
    }

    /** A2 : le message est enrichi de la priorité, de l'échéance SLA, du coût et de la cause probable. */
    public void publishConfirmed(LeakDetection l, String reason) {
        LocalDateTime now = LocalDateTime.now();
        double loss = l.getEstimatedLossM3Day() == null ? 0 : l.getEstimatedLossM3Day();
        long slaHours = (long) SlaPolicy.maxHours(l.getRiskLevel());
        publish("leak.confirmed", new Events.LeakConfirmedEvent(
                UUID.randomUUID().toString(), "leak.confirmed", l.getId(), l.getBuildingId(),
                name(l.getRiskLevel()), priority(l.getRiskLevel()), now.plusHours(slaHours),
                r2(loss), r2(loss * WATER_PRICE_TND), probableCause(l.getMethod()), reason, now));
    }

    /**
     * A2 : demande une intervention à service-interventions.
     * Ce service refuse un eventId déjà reçu : un eventId stable par fuite évite donc deux interventions,
     * même si la fuite est confirmée deux fois en même temps.
     * Une réparation inefficace garde un nouvel eventId, car elle demande une nouvelle intervention.
     */
    public void publishAlertConfirmed(LeakDetection l, String reason) {
        UUID eventId = REPAIR_FAILED.equals(reason)
                ? UUID.randomUUID()
                : UUID.nameUUIDFromBytes(("leak.alert.confirmed:" + l.getId()).getBytes(StandardCharsets.UTF_8));
        publish("leak.alert.confirmed", new Events.LeakAlertConfirmedEvent(
                eventId, l.getId(), l.getBuildingId(), name(l.getRiskLevel()), l.getEstimatedLossM3Day()));
    }

    public void publishResolved(LeakDetection l, Long interventionId, double durationDays) {
        double loss = l.getEstimatedLossM3Day() == null ? 0 : l.getEstimatedLossM3Day();
        publish("leak.resolved", new Events.LeakResolvedEvent(
                UUID.randomUUID().toString(), "leak.resolved", l.getId(), l.getBuildingId(),
                interventionId, r2(durationDays), r2(loss * 30), r2(loss * 30 * WATER_PRICE_TND),
                LocalDateTime.now()));
    }

    private void publish(String routingKey, Object payload) {
        try {
            byte[] body = objectMapper.writeValueAsBytes(payload);
            MessageProperties props = new MessageProperties();
            props.setContentType(MessageProperties.CONTENT_TYPE_JSON);
            props.setContentEncoding("UTF-8");
            rabbitTemplate.send(RabbitConfig.EXCHANGE, routingKey, new Message(body, props));
            log.info("[EVENT] {} publié : {}", routingKey, new String(body, StandardCharsets.UTF_8));
        } catch (Exception e) {
            log.error("[EVENT] publication de {} impossible", routingKey, e);
        }
    }

    private static String priority(RiskLevel r) {
        if (r == null) return "NORMALE";
        return switch (r) {
            case CRITICAL -> "URGENTE";
            case HIGH -> "HAUTE";
            case MEDIUM -> "NORMALE";
            case LOW -> "BASSE";
        };
    }

    private static String probableCause(DetectionMethod m) {
        if (m != null && m.name().contains("NIGHT")) {
            return "Écoulement continu la nuit : chasse d'eau, robinet ou canalisation qui fuit";
        }
        return "Surconsommation persistante : canalisation ou équipement défectueux";
    }

    private static String name(Enum<?> e) {
        return e == null ? null : e.name();
    }

    private static double r2(double v) {
        return Math.round(v * 100) / 100.0;
    }
}
