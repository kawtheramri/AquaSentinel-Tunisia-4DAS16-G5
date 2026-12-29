package com.aquasentinel.servicedetectionfuites;

import com.aquasentinel.servicedetectionfuites.messaging.RabbitConfig;
import com.aquasentinel.servicedetectionfuites.model.*;
import com.aquasentinel.servicedetectionfuites.repository.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Création automatique d'une fuite par measurement.recorded (MongoDB et RabbitMQ doivent être démarrés). */
@SpringBootTest
class MeasurementRecordedRabbitTests {

    private static final long BUILDING = 999_001L;   // bâtiment fictif, réservé à ce test

    @Autowired RabbitTemplate rabbit;
    @Autowired LeakDetectionRepository leakRepo;
    @Autowired LeakStatusHistoryRepository historyRepo;
    @Autowired BuildingFlowProfileRepository profileRepo;
    @Autowired ProcessedEventRepository processedRepo;

    private final String run = UUID.randomUUID().toString();
    private final List<String> eventIds = new ArrayList<>();

    @AfterEach
    void clean() {
        leakRepo.findByBuildingId(BUILDING).forEach(l -> {
            historyRepo.deleteByLeakDetectionId(l.getId());
            leakRepo.deleteById(l.getId());
        });
        profileRepo.deleteById(BUILDING);
        processedRepo.deleteAllById(eventIds);
    }

    @Test
    void deuxPicsApresLApprentissage_creentUneFuite() throws Exception {
        for (double m3 : new double[]{10, 10, 10, 14}) publishAndWait(m3);
        assertThat(leakRepo.findByBuildingId(BUILDING)).isEmpty();   // un seul pic ne suffit pas

        String lastEvent = publishAndWait(14);

        List<LeakDetection> leaks = leakRepo.findByBuildingId(BUILDING);
        assertThat(leaks).hasSize(1);
        LeakDetection leak = leaks.get(0);
        assertThat(leak.getMeasurementId()).isEqualTo(lastEvent);    // id du relevé, pas MANUEL-
        assertThat(leak.getMethod()).isEqualTo(DetectionMethod.SUDDEN_PEAK);
        assertThat(leak.getMeasuredValue()).isEqualTo(14);
        assertThat(leak.getExpectedValue()).isEqualTo(10);
        assertThat(leak.getRiskLevel()).isEqualTo(RiskLevel.MEDIUM);
        assertThat(leak.getStatus()).isEqualTo(DetectionStatus.NEW);
    }

    /** Publie un relevé journalier et attend que le service l'ait traité. */
    private String publishAndWait(double m3) throws Exception {
        String id = "TEST-" + run + "-" + eventIds.size();
        eventIds.add(id);
        String json = """
                {"eventId":"%s","measurementId":"%s","buildingId":%d,"measuredAt":"2026-12-%02dT12:00:00","consumptionM3":%s,"periodHours":24}"""
                .formatted(id, id, BUILDING, 10 + eventIds.size(), m3);
        rabbit.send(RabbitConfig.EXCHANGE, "measurement.recorded",
                MessageBuilder.withBody(json.getBytes(StandardCharsets.UTF_8)).setContentType("application/json").build());
        Instant end = Instant.now().plus(Duration.ofSeconds(15));
        while (!processedRepo.existsById(id)) {
            assertThat(Instant.now()).as("relevé %s non traité après 15 s", id).isBefore(end);
            Thread.sleep(100);
        }
        return id;
    }
}
