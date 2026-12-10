package com.aquasentinel.servicebatiments.health;

public final class HealthBlocks {

    private HealthBlocks() {}

    public record ConsumptionHealth(String source, Integer readings, Double avgDailyM3,
                                    Double litersPerPersonDay, Double normLitersPerPersonDay,
                                    Double vsNormPct, Double trendPct) {}

    public record LeakHealth(String source, Integer open, Integer critical, Double lossM3Day) {}

    public record MaintenanceHealth(String source, Integer active, Integer overdue) {}

    public record BillingHealth(String source, Integer invoices, Double lastInvoiceTnd,
                                Double unpaidTnd, Double trendPct) {}
}
