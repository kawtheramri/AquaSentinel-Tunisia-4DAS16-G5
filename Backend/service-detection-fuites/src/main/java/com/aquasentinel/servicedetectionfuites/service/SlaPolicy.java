package com.aquasentinel.servicedetectionfuites.service;

import com.aquasentinel.servicedetectionfuites.model.RiskLevel;

public final class SlaPolicy {
    private SlaPolicy() {}

    public static double maxHours(RiskLevel risk) {
        if (risk == null) return 168;
        return switch (risk) {
            case CRITICAL -> 24;
            case HIGH -> 48;
            case MEDIUM -> 168;
            case LOW -> 336;
        };
    }
}
