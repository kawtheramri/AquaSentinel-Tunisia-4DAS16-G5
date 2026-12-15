package event;

import java.time.LocalDate;
import java.util.UUID;

public record TechnicianUnavailable(UUID eventId, Long technicianId, Reason reason,
                                    LocalDate unavailableFrom, LocalDate unavailableUntil) {
    public enum Reason { DEACTIVATED, LEAVE, SUSPENDED }
}
