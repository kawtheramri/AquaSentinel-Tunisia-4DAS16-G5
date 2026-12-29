package com.aquasentinel.servicepiecesrechange.messaging;

import java.util.UUID;

public record PartRestockedEvent(
        UUID eventId,
        String partReference,
        Integer availableQuantity
) {}
