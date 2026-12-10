package com.aquasentinel.servicepiecesrechange.integration.dto;

public record BuildingDto(
        Long id,
        String code,
        String name,
        String type,
        String status,
        String address,
        String city,
        Double surfaceM2,
        Integer occupantsCount,
        String tariffCategory
) {
    public boolean isCritical() {
        if (type == null) return false;
        return "HOSPITAL".equalsIgnoreCase(type)
                || "PUBLIC_BUILDING".equalsIgnoreCase(type)
                || "HOTEL".equalsIgnoreCase(type)
                || "FACTORY".equalsIgnoreCase(type);
    }
}
