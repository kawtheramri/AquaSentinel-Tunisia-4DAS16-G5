package event;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public record InterventionCompleted(UUID eventId, Long maintenanceRequestId, String leakDetectionId,
        Long buildingId, String result, List<ConsumedPart> parts, LocalDateTime completedAt) {
    public record ConsumedPart(String reference, Integer quantity) { }
}
