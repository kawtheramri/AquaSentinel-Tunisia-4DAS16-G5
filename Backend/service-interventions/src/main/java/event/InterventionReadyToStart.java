package event;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record InterventionReadyToStart(UUID eventId, Long maintenanceRequestId,
        List<Long> technicianIds, LocalDate scheduledDate) { }
