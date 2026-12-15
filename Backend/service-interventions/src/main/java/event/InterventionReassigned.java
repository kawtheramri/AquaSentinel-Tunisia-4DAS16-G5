package event;

import entity.enums.Priority;
import java.time.LocalDate;
import java.util.UUID;

public record InterventionReassigned(UUID eventId, Long maintenanceRequestId, Long fromTechnicianId,
                                     Long toTechnicianId, Priority priority, LocalDate scheduledDate,
                                     Outcome outcome, boolean escalated) {
    public enum Outcome { REASSIGNED, UNASSIGNED, NEEDS_ATTENTION }
}
