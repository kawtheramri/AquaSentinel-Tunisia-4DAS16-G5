package com.aquasentinel.servicepiecesrechange.integration.dto;

public record UserDto(
        Long id,
        String firstName,
        String lastName,
        String email,
        String status,
        String role,
        TechnicianProfileDto technicianProfile
) {
    public record TechnicianProfileDto(Long id, String speciality, String serviceZone, String availability) {}

    public boolean isAvailableTechnician() {
        return "TECHNICIEN".equalsIgnoreCase(role)
                && "ACTIVE".equalsIgnoreCase(status)
                && technicianProfile != null
                && "AVAILABLE".equalsIgnoreCase(technicianProfile.availability());
    }
}
