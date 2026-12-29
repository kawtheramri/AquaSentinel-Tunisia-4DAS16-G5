package com.aquasentinel.servicepiecesrechange.messaging;

public final class MessagingConstants {
    private MessagingConstants() {}

    public static final String EXCHANGE = "aquasentinel.events";

    // inbound
    public static final String Q_LEAK_DETECTED = "spareparts.leak.detected.q";
    public static final String Q_MAINTENANCE_STATUS = "spareparts.maintenance.status.q";

    // audit : copie de tous les evenements spareparts.* emis (demonstration / supervision)
    public static final String Q_AUDIT = "spareparts.audit";
    public static final String RK_AUDIT = "spareparts.#";

    // routing keys consumed
    public static final String RK_LEAK_DETECTED = "leak.detected";
    public static final String RK_MAINTENANCE_STATUS_CHANGED = "maintenance.status.changed";

    // outbound
    public static final String RK_PART_RESTOCKED = "part.restocked";
    public static final String RK_STOCK_RISK = "spareparts.stock.risk";
    public static final String RK_RESERVATIONS_RECONCILED = "spareparts.reservations.reconciled";
    public static final String RK_RESERVATION_EXPIRED = "spareparts.reservation.expired";
    public static final String RK_RESTOCK_NEEDED = "spareparts.restock.needed";
}
