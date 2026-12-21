package event;

import java.util.UUID;

public record PartRestocked(UUID eventId, String partReference, Integer availableQuantity) { }
