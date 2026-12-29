package com.example.userservice.monitoring;

import com.example.userservice.entity.Availability;
import com.example.userservice.entity.RoleName;
import com.example.userservice.entity.UserStatus;
import com.example.userservice.repository.UserRepository;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.springframework.stereotype.Component;

/**
 * Métriques métier du User Service, exposées sur /actuator/prometheus
 * puis lues par Prometheus et affichées dans le tableau de bord Grafana.
 *
 *  - aquasentinel_users{status}                  : comptes par statut (jauge, lue en base)
 *  - aquasentinel_technicians{availability}      : techniciens par disponibilité (jauge)
 *  - aquasentinel_users_registered_total{role}   : comptes créés
 *  - aquasentinel_login_attempts_total{result}   : connexions réussies / échouées
 *  - aquasentinel_events_published_total{routing_key} : événements RabbitMQ envoyés
 *  - aquasentinel_events_consumed_total{routing_key}  : événements RabbitMQ reçus
 */
@Component
public class UserMetrics implements MeterBinder {

    private final UserRepository users;
    /** Remplacé par le registre Prometheus au démarrage (bindTo). */
    private MeterRegistry registry = new SimpleMeterRegistry();

    public UserMetrics(UserRepository users) {
        this.users = users;
    }

    @Override
    public void bindTo(MeterRegistry registry) {
        this.registry = registry;
        for (UserStatus status : UserStatus.values()) {
            Gauge.builder("aquasentinel.users", users, r -> r.countByStatus(status))
                    .description("Nombre de comptes par statut")
                    .tag("status", status.name())
                    .register(registry);
        }
        for (Availability availability : Availability.values()) {
            Gauge.builder("aquasentinel.technicians", users, r -> r.countTechniciansByAvailability(availability))
                    .description("Nombre de techniciens actifs par disponibilité")
                    .tag("availability", availability.name())
                    .register(registry);
        }
    }

    public void userRegistered(RoleName role) {
        counter("aquasentinel.users.registered", "Comptes créés", "role", role.name()).increment();
    }

    public void loginAttempt(boolean success) {
        counter("aquasentinel.login.attempts", "Tentatives de connexion", "result", success ? "success" : "failure").increment();
    }

    public void eventPublished(String routingKey) {
        counter("aquasentinel.events.published", "Événements RabbitMQ publiés", "routing_key", routingKey).increment();
    }

    public void eventConsumed(String routingKey) {
        counter("aquasentinel.events.consumed", "Événements RabbitMQ consommés", "routing_key", routingKey).increment();
    }

    private Counter counter(String name, String description, String tagKey, String tagValue) {
        return Counter.builder(name).description(description).tag(tagKey, tagValue).register(registry);
    }
}
