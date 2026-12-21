package com.example.userservice.dto;

import com.example.userservice.entity.Availability;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Réponses des fonctionnalités synchrones inter-services. */
public final class Insights {
    private Insights() {}

    /** S1 – charge de travail d'un technicien (User + Maintenance). */
    public record Workload(Long technicianId, String fullName, Availability declaredAvailability,
                           int activeInterventions, int inProgress, int overdue,
                           Map<String, Long> activeByPriority, int workloadScore, String workloadLevel,
                           LocalDate nextScheduledDate, int completedInterventions,
                           boolean availabilityConsistent, String recommendation) {}

    /** S2 – résultat d'une désactivation sécurisée (User + Maintenance). */
    public record SafeDeactivation(Responses.UserView user, int interventionsToReassign, String message) {}

    /** S3 – recommandation de technicien pour un bâtiment (User + Building + Leak Detection + Maintenance). */
    public record Recommendation(Long buildingId, String buildingName, String city, String urgency,
                                 String highestLeakRisk, int activeLeaks, double estimatedLossM3Day,
                                 List<Candidate> candidates, List<String> degradedServices) {}

    public record Candidate(Long technicianId, String fullName, String speciality, String serviceZone,
                            Availability availability, int workloadScore, int score, List<String> reasons) {}

    /** S4 – rapport de performance (User + Maintenance + Leak Detection + Building). */
    public record PerformanceReport(Long technicianId, String fullName, String speciality,
                                    int completedInterventions, int activeInterventions,
                                    Double averageResolutionHours, BigDecimal totalLaborCostTnd,
                                    double waterSavedM3PerDay, double waterSavedM3PerYear,
                                    int criticalLeaksResolved, List<String> buildingsServed,
                                    String badge, List<String> degradedServices) {}
}
