package service;

import dto.CompleteInterventionDTO;
import entity.enums.MaintenanceStatus;
import entity.enums.Priority;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Métriques métier de service-interventions (Prometheus via Micrometer).
 * N'altère ni les transactions, ni les règles métier, ni les endpoints.
 */
@Component
public class InterventionMetrics {

    private final Map<Priority, Counter> createdByPriority = new EnumMap<>(Priority.class);
    private final Map<CompleteInterventionDTO.Result, Counter> completedByResult = new EnumMap<>(CompleteInterventionDTO.Result.class);
    private final Map<MaintenanceStatus, AtomicReference<Double>> byStatus = new EnumMap<>(MaintenanceStatus.class);

    public InterventionMetrics(MeterRegistry registry) {
        for (Priority priority : Priority.values()) {
            createdByPriority.put(priority, Counter.builder("interventions_created_total")
                    .tags(Tags.of("priority", priority.name()))
                    .description("Nombre total d'interventions créées (étiquette priority)")
                    .register(registry));
        }
        for (CompleteInterventionDTO.Result result : CompleteInterventionDTO.Result.values()) {
            completedByResult.put(result, Counter.builder("interventions_completed_total")
                    .tags(Tags.of("result", result.name()))
                    .description("Nombre total d'interventions clôturées (étiquette result)")
                    .register(registry));
        }

        // Jauge interventions_by_status (étiquette status) : une série par statut,
        // valeur mise à jour à chaque lecture (getAll) via le repository.
        for (MaintenanceStatus status : MaintenanceStatus.values()) {
            AtomicReference<Double> ref = new AtomicReference<>(0.0);
            byStatus.put(status, ref);
            registry.gauge("interventions_by_status", Tags.of("status", status.name()), ref, AtomicReference::get);
        }
    }

    /** À appeler à chaque création d'intervention. */
    public void interventionCreated(Priority priority) {
        createdByPriority.get(priority).increment();
    }

    /** À appeler à chaque clôture d'intervention. */
    public void interventionCompleted(CompleteInterventionDTO.Result result) {
        completedByResult.get(result).increment();
    }

    /** Rafraîchit la jauge interventions_by_status à partir des comptages repository par statut. */
    public void refreshByStatus(Map<MaintenanceStatus, Long> counts) {
        byStatus.forEach((status, ref) -> ref.set(counts.getOrDefault(status, 0L).doubleValue()));
    }
}
