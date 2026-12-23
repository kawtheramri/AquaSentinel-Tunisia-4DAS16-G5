package com.aquasentinel.servicefacturation.messaging;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.LocalDateTime;

@JsonIgnoreProperties(ignoreUnknown = true)
public record LeakResolvedEvent(String leakId, Long buildingId, Long interventionId,
                                Double waterSavedM3PerMonth, LocalDateTime occurredAt) {}
