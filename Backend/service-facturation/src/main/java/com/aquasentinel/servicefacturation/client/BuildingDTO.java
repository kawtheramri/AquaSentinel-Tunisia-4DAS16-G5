
package com.aquasentinel.servicefacturation.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record BuildingDTO(
        String id,
        String code,
        String name,
        String type,
        String status,
        String address,
        String city,
        Double surfaceM2,
        Integer occupantsCount,
        String tariffCategory
) {}
