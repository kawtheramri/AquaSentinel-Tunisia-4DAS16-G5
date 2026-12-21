package com.example.userservice.service;

import com.example.userservice.dto.Remote;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Règles métier de la charge d'un technicien, calculées à partir des interventions
 * de Maintenance. Une intervention CRITICAL "pèse" plus qu'une LOW.
 */
public final class WorkloadCalculator {
    private WorkloadCalculator() {}

    public static int weight(String priority) {
        if (priority == null) return 1;
        return switch (priority) {
            case "CRITICAL" -> 5;
            case "HIGH" -> 3;
            case "MEDIUM" -> 2;
            default -> 1;
        };
    }

    /** Interventions en cours (ASSIGNED, IN_PROGRESS, WAITING_PART) où le technicien est affecté. */
    public static List<Remote.MaintenanceRequest> activeFor(Long technicianId, List<Remote.MaintenanceRequest> all) {
        return all.stream().filter(r -> r.isOpenWork() && r.activeFor(technicianId)).toList();
    }

    public static int score(List<Remote.MaintenanceRequest> active) {
        return active.stream().mapToInt(r -> weight(r.priority())).sum();
    }

    public static String level(int score) {
        if (score == 0) return "FREE";
        if (score <= 4) return "NORMAL";
        if (score <= 8) return "HIGH";
        return "OVERLOADED";
    }

    public static int overdue(List<Remote.MaintenanceRequest> active, LocalDate today) {
        return (int) active.stream()
                .filter(r -> !"IN_PROGRESS".equals(r.status()) && r.scheduledDate() != null && r.scheduledDate().isBefore(today))
                .count();
    }

    public static Map<String, Long> byPriority(List<Remote.MaintenanceRequest> active) {
        Map<String, Long> map = new TreeMap<>();
        for (Remote.MaintenanceRequest r : active) map.merge(r.priority() == null ? "UNKNOWN" : r.priority(), 1L, Long::sum);
        return map;
    }
}
