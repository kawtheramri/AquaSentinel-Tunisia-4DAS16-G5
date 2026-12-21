package com.example.userservice;

import com.example.userservice.client.BuildingGateway;
import com.example.userservice.client.LeakClient;
import com.example.userservice.client.MaintenanceClient;
import com.example.userservice.dto.Insights;
import com.example.userservice.dto.Remote;
import com.example.userservice.entity.*;
import com.example.userservice.exception.ApiException;
import com.example.userservice.messaging.UserEvents;
import com.example.userservice.repository.ProcessedEventRepository;
import com.example.userservice.repository.UserRepository;
import com.example.userservice.service.TechnicianInsightService;
import com.example.userservice.service.TechnicianWorkloadSync;
import com.example.userservice.service.WorkloadCalculator;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class InterServiceLogicTest {

    private static User technician(long id, Availability availability) {
        User u = new User("Sami", "Trabelsi", "sami" + id + "@example.com", null, "hash", new Role(RoleName.TECHNICIAN, "Tech"));
        ReflectionTestUtils.setField(u, "id", id);
        TechnicianProfile p = new TechnicianProfile("Plomberie", "Tunis");
        p.setAvailability(availability);
        u.setTechnicianProfile(p);
        return u;
    }

    private static Remote.MaintenanceRequest request(long id, String status, String priority, Long technicianId) {
        return new Remote.MaintenanceRequest(id, 1L, null, priority, status, LocalDate.now().plusDays(1), null, 2.0,
                null, null, List.of(new Remote.Assignment(1L, technicianId, LocalDateTime.now().minusHours(2), null, null)));
    }

    @Test
    void workloadWeightsCriticalInterventions() {
        List<Remote.MaintenanceRequest> all = List.of(
                request(1, "ASSIGNED", "CRITICAL", 7L),
                request(2, "IN_PROGRESS", "HIGH", 7L),
                request(3, "COMPLETED", "LOW", 7L),
                request(4, "ASSIGNED", "LOW", 99L));
        List<Remote.MaintenanceRequest> active = WorkloadCalculator.activeFor(7L, all);
        assertEquals(2, active.size());
        assertEquals(8, WorkloadCalculator.score(active));
        assertEquals("HIGH", WorkloadCalculator.level(8));
        assertEquals("OVERLOADED", WorkloadCalculator.level(9));
    }

    @Test
    void safeDeactivationRefusedWhenInterventionInProgress() {
        UserRepository users = mock(UserRepository.class);
        MaintenanceClient maintenance = mock(MaintenanceClient.class);
        User tech = technician(7L, Availability.BUSY);
        when(users.findById(7L)).thenReturn(Optional.of(tech));
        when(maintenance.findAll()).thenReturn(List.of(request(1, "IN_PROGRESS", "HIGH", 7L)));
        List<Object> published = new ArrayList<>();
        TechnicianInsightService service = new TechnicianInsightService(users, maintenance, mock(LeakClient.class),
                mock(BuildingGateway.class), published::add);

        ApiException ex = assertThrows(ApiException.class, () -> service.deactivateSafely(7L));
        assertEquals(409, ex.getStatus().value());
        assertEquals(UserStatus.ACTIVE, tech.getStatus());
        assertTrue(published.isEmpty());
    }

    @Test
    void safeDeactivationPublishesEventsAndCountsReassignments() {
        UserRepository users = mock(UserRepository.class);
        MaintenanceClient maintenance = mock(MaintenanceClient.class);
        User tech = technician(7L, Availability.AVAILABLE);
        when(users.findById(7L)).thenReturn(Optional.of(tech));
        when(maintenance.findAll()).thenReturn(List.of(request(1, "ASSIGNED", "HIGH", 7L)));
        List<Object> published = new ArrayList<>();
        TechnicianInsightService service = new TechnicianInsightService(users, maintenance, mock(LeakClient.class),
                mock(BuildingGateway.class), published::add);

        Insights.SafeDeactivation result = service.deactivateSafely(7L);
        assertEquals(1, result.interventionsToReassign());
        assertEquals(UserStatus.INACTIVE, tech.getStatus());
        assertTrue(published.stream().anyMatch(e -> e instanceof UserEvents.UserDeactivated));
        assertTrue(published.stream().anyMatch(e -> e instanceof UserEvents.TechnicianUnavailable t
                && t.reason() == UserEvents.Reason.DEACTIVATED));
    }

    @Test
    void completedInterventionFreesTechnicianOnlyOnce() throws Exception {
        UserRepository users = mock(UserRepository.class);
        ProcessedEventRepository processed = mock(ProcessedEventRepository.class);
        MaintenanceClient maintenance = mock(MaintenanceClient.class);
        User tech = technician(7L, Availability.BUSY);
        when(users.findById(7L)).thenReturn(Optional.of(tech));
        when(maintenance.findById(10L)).thenReturn(request(10, "COMPLETED", "HIGH", 7L));
        when(maintenance.findAll()).thenReturn(List.of(request(10, "COMPLETED", "HIGH", 7L)));
        when(processed.existsById("evt-1")).thenReturn(false, true);

        TechnicianWorkloadSync sync = new TechnicianWorkloadSync(users, processed, maintenance);
        var event = new ObjectMapper().readTree("{\"eventId\":\"evt-1\",\"maintenanceRequestId\":10}");
        sync.onInterventionCompleted("evt-1", event);
        sync.onInterventionCompleted("evt-1", event); // doublon ignoré

        assertEquals(Availability.AVAILABLE, tech.getTechnicianProfile().getAvailability());
        assertEquals(1, tech.getTechnicianProfile().getCompletedInterventions());
        verify(processed, times(1)).save(any());
    }

    @Test
    void readyEventMarksTechniciansBusy() throws Exception {
        UserRepository users = mock(UserRepository.class);
        ProcessedEventRepository processed = mock(ProcessedEventRepository.class);
        User tech = technician(7L, Availability.AVAILABLE);
        when(users.findById(7L)).thenReturn(Optional.of(tech));
        TechnicianWorkloadSync sync = new TechnicianWorkloadSync(users, processed, mock(MaintenanceClient.class));

        sync.onInterventionReady("evt-2", new ObjectMapper().readTree("{\"maintenanceRequestId\":3,\"technicianIds\":[7]}"));
        assertEquals(Availability.BUSY, tech.getTechnicianProfile().getAvailability());
    }
}
