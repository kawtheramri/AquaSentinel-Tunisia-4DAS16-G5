package event;

import java.time.LocalDateTime;
import java.util.List;

public record MaintenanceStatusChanged(
        String eventId,
        Long maintenanceRequestId,
        String oldStatus,
        String newStatus,
        LocalDateTime changedAt,
        List<PartUsage> partsUsed
) {
    public record PartUsage(String partReference, Integer quantity) {}
}
