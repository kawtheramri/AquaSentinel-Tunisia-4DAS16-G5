package com.aquasentinel.servicefacturation.service;

import com.aquasentinel.servicefacturation.enums.TariffCategory;

/** Quota commun à la facturation et à la surveillance (hypothèses métier). */
public final class QuotaPolicy {

    private QuotaPolicy() {}

    public static double quota(TariffCategory category, int occupants, long days) {
        double perPersonPerDay = switch (category) {
            case DOMESTIC -> 0.15;
            case HOTEL -> 0.30;
            case COMMERCIAL -> 0.05;
            case INDUSTRIAL -> 0.10;
        };
        return Math.round(perPersonPerDay * occupants * days * 100) / 100.0;
    }
}
