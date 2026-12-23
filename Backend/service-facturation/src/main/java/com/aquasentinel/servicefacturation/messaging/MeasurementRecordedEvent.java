package com.aquasentinel.servicefacturation.messaging;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.LocalDateTime;

@JsonIgnoreProperties(ignoreUnknown = true)
public record MeasurementRecordedEvent(String eventId, String measurementId, Long buildingId,
                                       LocalDateTime measuredAt, Double consumptionM3) {}
