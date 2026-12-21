package event;

import java.util.UUID;

public record LeakAlertConfirmed(UUID eventId, String leakDetectionId, Long buildingId,
                                 String severity, Double estimatedLossM3Day) { }
