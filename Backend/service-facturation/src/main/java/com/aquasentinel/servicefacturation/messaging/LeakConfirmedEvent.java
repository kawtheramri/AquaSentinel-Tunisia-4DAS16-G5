package com.aquasentinel.servicefacturation.messaging;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.LocalDateTime;

@JsonIgnoreProperties(ignoreUnknown = true)
public record LeakConfirmedEvent(String leakId, Long buildingId, LocalDateTime occurredAt) {}
