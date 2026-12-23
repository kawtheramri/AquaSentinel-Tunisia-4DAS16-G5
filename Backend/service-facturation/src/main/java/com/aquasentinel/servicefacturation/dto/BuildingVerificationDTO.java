
package com.aquasentinel.servicefacturation.dto;

import com.aquasentinel.servicefacturation.client.BuildingDTO;

public record BuildingVerificationDTO(
        Long buildingId,
        boolean exists,
        boolean active,
        String message,
        BuildingDTO building
) {}
