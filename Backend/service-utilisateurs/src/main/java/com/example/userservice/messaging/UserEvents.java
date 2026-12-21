package com.example.userservice.messaging;

import com.example.userservice.entity.User;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

/** Événements publiés par le User Service sur l'exchange aquasentinel.events. */
public final class UserEvents {
    private UserEvents() {}

    /** Mêmes valeurs que l'enum TechnicianUnavailable.Reason du service Maintenance. */
    public enum Reason { DEACTIVATED, LEAVE, SUSPENDED }

    /** A1 – clé user.deactivated. Consommateur : Building (bâtiments du gestionnaire -> TO_ASSIGN). */
    public record UserDeactivated(String eventId, String eventType, Long userId, String email, String role,
                                  String reason, LocalDateTime occurredAt) {
        public static UserDeactivated of(User u, String reason) {
            return new UserDeactivated(UUID.randomUUID().toString(), "USER_DEACTIVATED", u.getId(), u.getEmail(),
                    u.getRole().getName().name(), reason, LocalDateTime.now());
        }
    }

    /** A2 – clé user.technician.unavailable. Consommateur : Maintenance (réaffectation des interventions). */
    public record TechnicianUnavailable(String eventId, Long technicianId, Reason reason,
                                        LocalDate unavailableFrom, LocalDate unavailableUntil) {
        public static TechnicianUnavailable of(Long technicianId, Reason reason, LocalDate from, LocalDate until) {
            return new TechnicianUnavailable(UUID.randomUUID().toString(), technicianId, reason, from, until);
        }
    }
}
