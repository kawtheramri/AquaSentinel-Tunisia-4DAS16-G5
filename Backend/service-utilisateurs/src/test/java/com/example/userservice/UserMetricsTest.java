package com.example.userservice;

import com.example.userservice.entity.Availability;
import com.example.userservice.entity.RoleName;
import com.example.userservice.entity.UserStatus;
import com.example.userservice.monitoring.UserMetrics;
import com.example.userservice.repository.UserRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Les métriques métier lues par Prometheus ont les bons noms, tags et valeurs. */
class UserMetricsTest {

    @Test
    void gaugesAndCountersAreExposed() {
        UserRepository repo = mock(UserRepository.class);
        when(repo.countByStatus(UserStatus.ACTIVE)).thenReturn(7L);
        when(repo.countTechniciansByAvailability(Availability.BUSY)).thenReturn(2L);

        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        UserMetrics metrics = new UserMetrics(repo);
        metrics.bindTo(registry);

        metrics.userRegistered(RoleName.TECHNICIAN);
        metrics.loginAttempt(false);
        metrics.loginAttempt(false);
        metrics.eventPublished("user.deactivated");

        assertEquals(7.0, registry.get("aquasentinel.users").tag("status", "ACTIVE").gauge().value());
        assertEquals(2.0, registry.get("aquasentinel.technicians").tag("availability", "BUSY").gauge().value());
        assertEquals(1.0, registry.get("aquasentinel.users.registered").tag("role", "TECHNICIAN").counter().count());
        assertEquals(2.0, registry.get("aquasentinel.login.attempts").tag("result", "failure").counter().count());
        assertEquals(1.0, registry.get("aquasentinel.events.published").tag("routing_key", "user.deactivated").counter().count());
    }
}
