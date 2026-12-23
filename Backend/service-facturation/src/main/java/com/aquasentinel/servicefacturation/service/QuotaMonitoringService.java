package com.aquasentinel.servicefacturation.service;

import com.aquasentinel.servicefacturation.config.RabbitConfig;
import com.aquasentinel.servicefacturation.dto.BuildingVerificationDTO;
import com.aquasentinel.servicefacturation.entity.QuotaAlert;
import com.aquasentinel.servicefacturation.enums.AlertLevel;
import com.aquasentinel.servicefacturation.enums.TariffCategory;
import com.aquasentinel.servicefacturation.messaging.MeasurementRecordedEvent;
import com.aquasentinel.servicefacturation.repository.QuotaAlertRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A3 : à chaque relevé, compare la consommation du mois au quota,
 * projette la fin de mois et publie une alerte (une seule par niveau).
 */
@Service
public class QuotaMonitoringService {

    private static final Logger log = LoggerFactory.getLogger(QuotaMonitoringService.class);

    private final BuildingVerificationService buildingService;
    private final ConsumptionService consumptionService;
    private final QuotaAlertRepository repository;
    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;

    public QuotaMonitoringService(BuildingVerificationService buildingService,
                                  ConsumptionService consumptionService,
                                  QuotaAlertRepository repository,
                                  RabbitTemplate rabbitTemplate,
                                  ObjectMapper objectMapper) {
        this.buildingService = buildingService;
        this.consumptionService = consumptionService;
        this.repository = repository;
        this.rabbitTemplate = rabbitTemplate;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public void check(MeasurementRecordedEvent event) {
        BuildingVerificationDTO check = buildingService.verifyBuilding(event.buildingId());
        if (!check.active() || check.building().occupantsCount() == null
                || check.building().tariffCategory() == null) {
            log.warn("[A3] bâtiment {} non surveillé (inactif ou profil incomplet)", event.buildingId());
            return;
        }

        LocalDate day = event.measuredAt().toLocalDate();
        YearMonth month = YearMonth.from(day);
        double consumed = consumptionService
                .summarize(event.buildingId(), month.atDay(1), day)
                .totalConsumptionM3().doubleValue();
        double quota = QuotaPolicy.quota(
                TariffCategory.valueOf(check.building().tariffCategory().trim().toUpperCase()),
                check.building().occupantsCount(), month.lengthOfMonth());
        double projected = Math.round(consumed / day.getDayOfMonth() * month.lengthOfMonth() * 100) / 100.0;

        AlertLevel level;
        if (consumed > quota) {
            level = AlertLevel.EXCEEDED;
        } else if (consumed >= 0.8 * quota || projected > quota) {
            level = AlertLevel.WARNING;
        } else {
            return;
        }
        if (repository.existsByBuildingIdAndBillingMonthAndLevel(event.buildingId(), month.toString(), level)) {
            return;
        }

        QuotaAlert alert = new QuotaAlert();
        alert.setBuildingId(event.buildingId());
        alert.setBillingMonth(month.toString());
        alert.setLevel(level);
        alert.setConsumedM3(consumed);
        alert.setQuotaM3(quota);
        alert.setProjectedM3(projected);
        repository.saveAndFlush(alert);
        publish(alert);
    }

    private void publish(QuotaAlert alert) {
        String key = alert.getLevel() == AlertLevel.EXCEEDED ? "billing.quota.exceeded" : "billing.quota.warning";
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("buildingId", alert.getBuildingId());
        payload.put("month", alert.getBillingMonth());
        payload.put("consumedM3", alert.getConsumedM3());
        payload.put("quotaM3", alert.getQuotaM3());
        payload.put("projectedM3", alert.getProjectedM3());
        try {
            MessageProperties props = new MessageProperties();
            props.setContentType(MessageProperties.CONTENT_TYPE_JSON);
            rabbitTemplate.send(RabbitConfig.EXCHANGE, key,
                    new Message(objectMapper.writeValueAsBytes(payload), props));
            log.info("[A3] {} publié : {}", key, payload);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Alerte impossible à sérialiser", e);
        }
    }
}
