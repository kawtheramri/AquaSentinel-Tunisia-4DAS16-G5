package com.example.userservice.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Données lues dans les autres microservices (seuls les champs utiles sont gardés). */
public final class Remote {
    private Remote() {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record MaintenanceRequest(Long id, Long buildingId, String leakDetectionId, String priority, String status,
                                     LocalDate scheduledDate, LocalDateTime completedAt, Double estimatedLossM3Day,
                                     BigDecimal laborCost, BigDecimal partsCost, List<Assignment> assignments) {
        public List<Assignment> safeAssignments() { return assignments == null ? List.of() : assignments; }

        /** Le technicien est-il actuellement affecté (affectation non clôturée) ? */
        public boolean activeFor(Long technicianId) {
            return safeAssignments().stream().anyMatch(a -> technicianId.equals(a.technicianId()) && a.unassignedAt() == null);
        }

        public LocalDateTime assignedAtFor(Long technicianId) {
            return safeAssignments().stream().filter(a -> technicianId.equals(a.technicianId()) && a.unassignedAt() == null)
                    .map(Assignment::assignedAt).findFirst().orElse(null);
        }

        public boolean isOpenWork() {
            return "ASSIGNED".equals(status) || "IN_PROGRESS".equals(status) || "WAITING_PART".equals(status);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Assignment(Long id, Long technicianId, LocalDateTime assignedAt, LocalDateTime unassignedAt, String reason) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Leak(String id, Long buildingId, Long maintenanceRequestId, Double estimatedLossM3Day,
                       String riskLevel, String status) {}

    public record Building(Long id, String code, String name, String city, String status, Integer occupantsCount) {}
}
