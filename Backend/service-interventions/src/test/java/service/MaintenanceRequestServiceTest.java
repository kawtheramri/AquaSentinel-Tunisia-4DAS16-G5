package service;

import dto.AssignmentDTOs;
import dto.ReservePartsDTO;
import entity.MaintenanceRequest;
import entity.PartUsage;
import entity.TechnicianAssignment;
import entity.enums.MaintenanceStatus;
import entity.enums.Priority;
import entity.enums.ReservationStatus;
import exception.BusinessException;
import exception.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import repository.MaintenanceRequestRepository;
import repository.PartUsageRepository;
import repository.StatusHistoryRepository;
import repository.TechnicianAssignmentRepository;
import support.RestClientStub;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MaintenanceRequestServiceTest {
    @Mock MaintenanceRequestRepository requests;
    @Mock TechnicianAssignmentRepository assignments;
    @Mock PartUsageRepository usages;
    @Mock StatusHistoryRepository history;
    RestClientStub remote;
    MaintenanceRequestService service;

    @BeforeEach void setUp() { remote=new RestClientStub(); service=new MaintenanceRequestService(requests, assignments, usages, history, remote.builder(), new InterventionMetrics(new io.micrometer.core.instrument.simple.SimpleMeterRegistry())); }

    private MaintenanceRequest request(MaintenanceStatus status) {
        MaintenanceRequest r=new MaintenanceRequest(); r.setId(41L); r.setBuildingId(7L); r.setStatus(status);
        r.setPriority(Priority.HIGH); r.setScheduledDate(LocalDate.of(2026,12,20)); return r;
    }
    private AssignmentDTOs.Technician tech(long id) {
        return new AssignmentDTOs.Technician(id,"Tech"+id,"Name","ACTIVE","CONFIRME",new AssignmentDTOs.Technician.Profile("fuite"));
    }
    private void users(List<AssignmentDTOs.Technician> list) {
        remote.respond("GET","http://service-utilisateurs/api/users?role=TECHNICIAN&status=ACTIVE&active=true",new AssignmentDTOs.TechnicianPage(list));
    }

    @Test void assignChoosesTechnicianWithLowestActiveLoadAndWritesAssignmentAndHistory() {
        MaintenanceRequest r=request(MaintenanceStatus.OPEN); when(requests.findById(41L)).thenReturn(Optional.of(r));
        users(List.of(tech(1),tech(2)));
        when(assignments.countActive(eq(1L),anyCollection())).thenReturn(2L);
        when(assignments.countActive(eq(2L),anyCollection())).thenReturn(0L);
        when(assignments.countActiveOnDate(anyLong(),anyCollection(),any())).thenReturn(0L);

        AssignmentDTOs.AssignmentResult result=service.assign(41L);

        assertThat(result.technicianId()).isEqualTo(2L); assertThat(r.getStatus()).isEqualTo(MaintenanceStatus.ASSIGNED);
        assertThat(r.getAssignments()).singleElement().satisfies(a -> {
            assertThat(a.getTechnicianId()).isEqualTo(2L); assertThat(a.getMaintenanceRequest()).isSameAs(r); assertThat(a.getAssignedAt()).isNotNull();
        });
        assertThat(r.getHistory()).singleElement().satisfies(h -> {
            assertThat(h.getOldStatus()).isEqualTo(MaintenanceStatus.OPEN); assertThat(h.getNewStatus()).isEqualTo(MaintenanceStatus.ASSIGNED);
        });
        verify(requests).save(r);
    }

    @Test void assignCriticalRejectsNonConfirmedTechniciansAndMarksReassignment() {
        MaintenanceRequest r=request(MaintenanceStatus.OPEN); r.setPriority(Priority.CRITICAL);
        when(requests.findById(41L)).thenReturn(Optional.of(r));
        users(List.of(new AssignmentDTOs.Technician(1L,"A","B","ACTIVE","JUNIOR",null)));

        assertThatThrownBy(() -> service.assign(41L)).isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException)e).getStatus()).isEqualTo(org.springframework.http.HttpStatus.CONFLICT);
        assertThat(r.getStatus()).isEqualTo(MaintenanceStatus.OPEN); assertThat(r.isToReassign()).isTrue();
        verify(requests).save(r);
    }

    @Test void assignRejectsNonOpenRequestBeforeCallingUsers() {
        when(requests.findById(41L)).thenReturn(Optional.of(request(MaintenanceStatus.ASSIGNED)));
        assertThatThrownBy(() -> service.assign(41L)).isInstanceOfSatisfying(BusinessException.class,
                e -> assertThat(e.getStatus()).isEqualTo(org.springframework.http.HttpStatus.CONFLICT));
        assertThat(remote.calls()).isEmpty();
    }

    @Test void assignExcludesTechnicianAlreadyAssignedTwiceOnScheduledDate() {
        MaintenanceRequest r=request(MaintenanceStatus.OPEN); when(requests.findById(41L)).thenReturn(Optional.of(r));
        users(List.of(tech(1),tech(2)));
        when(assignments.countActive(anyLong(),anyCollection())).thenReturn(0L);
        when(assignments.countActiveOnDate(eq(1L),anyCollection(),eq(r.getScheduledDate()))).thenReturn(2L);
        when(assignments.countActiveOnDate(eq(2L),anyCollection(),eq(r.getScheduledDate()))).thenReturn(1L);
        assertThat(service.assign(41L).technicianId()).isEqualTo(2L);
    }

    @Test void assignReturns404WhenRequestDoesNotExist() {
        when(requests.findById(41L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.assign(41L)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test void assignMapsUserServiceOutageTo503() {
        when(requests.findById(41L)).thenReturn(Optional.of(request(MaintenanceStatus.OPEN)));
        remote.fail("GET","http://service-utilisateurs/api/users?role=TECHNICIAN&status=ACTIVE&active=true",new ResourceAccessException("offline"));
        assertThatThrownBy(() -> service.assign(41L)).isInstanceOfSatisfying(BusinessException.class,
                e -> assertThat(e.getStatus()).isEqualTo(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE));
    }

    @Test void reservePartsSuccessSavesReservedUsageAndCalculatedCost() {
        MaintenanceRequest r=request(MaintenanceStatus.ASSIGNED); when(requests.findById(41L)).thenReturn(Optional.of(r));
        when(usages.existsByMaintenanceRequestIdAndReservationStatus(41L,ReservationStatus.RESERVED)).thenReturn(false);
        Map<String,Object> part=Map.of("availableQuantity",10,"unitPrice",new BigDecimal("4.25"));
        remote.respond("GET","http://service-pieces-rechange/api/parts/reference/PIPE-20",part);
        remote.respond("POST","http://service-pieces-rechange/api/parts/reserve",Map.of("id",808));

        ReservePartsDTO.ReservationResult result=service.reserveParts(41L,new ReservePartsDTO(List.of(new ReservePartsDTO.Item("PIPE-20",2))));

        assertThat(result.partsCost()).isEqualByComparingTo("8.50"); assertThat(r.getPartsCost()).isEqualByComparingTo("8.50");
        assertThat(r.getStatus()).isEqualTo(MaintenanceStatus.ASSIGNED);
        assertThat(r.getParts()).singleElement().satisfies(p -> {
            assertThat(p.getReservationStatus()).isEqualTo(ReservationStatus.RESERVED); assertThat(p.getReservationId()).isEqualTo(808L);
            assertThat(p.getUnitPrice()).isEqualByComparingTo("4.25");
        });
    }

    @Test void reservePartsShortagePersistsPendingLinesAndNeverCallsReserve() {
        MaintenanceRequest r=request(MaintenanceStatus.ASSIGNED); when(requests.findById(41L)).thenReturn(Optional.of(r));
        when(usages.existsByMaintenanceRequestIdAndReservationStatus(41L,ReservationStatus.RESERVED)).thenReturn(false);
        remote.respond("GET","http://service-pieces-rechange/api/parts/reference/PIPE-20",Map.of("availableQuantity",1,"unitPrice",new BigDecimal("3.00"),"substitutions",List.of("PIPE-25")));
        ReservePartsDTO dto=new ReservePartsDTO(List.of(new ReservePartsDTO.Item("PIPE-20",2)));
        assertThatThrownBy(() -> service.reserveParts(41L,dto)).isInstanceOfSatisfying(BusinessException.class,e -> {
            assertThat(e.getStatus()).isEqualTo(org.springframework.http.HttpStatus.CONFLICT); assertThat(e.getDetails()).isNotNull();
        });
        assertThat(r.getStatus()).isEqualTo(MaintenanceStatus.WAITING_PART);
        assertThat(r.getParts()).singleElement().satisfies(p -> assertThat(p.getReservationStatus()).isEqualTo(ReservationStatus.PENDING));
        assertThat(remote.calls()).noneMatch(c -> c.method().equals("POST")); verify(requests).save(r);
    }

    @Test void reservePartsCompensatesFirstReservationWhenSecondFails() {
        MaintenanceRequest r=request(MaintenanceStatus.ASSIGNED); when(requests.findById(41L)).thenReturn(Optional.of(r));
        when(usages.existsByMaintenanceRequestIdAndReservationStatus(41L,ReservationStatus.RESERVED)).thenReturn(false);
        remote.respond("GET","http://service-pieces-rechange/api/parts/reference/P1",Map.of("availableQuantity",5,"unitPrice",BigDecimal.ONE));
        remote.respond("GET","http://service-pieces-rechange/api/parts/reference/P2",Map.of("availableQuantity",5,"unitPrice",BigDecimal.ONE));
        remote.respond("POST","http://service-pieces-rechange/api/parts/reserve",Map.of("id",919),new ResourceAccessException("timeout"));
        assertThatThrownBy(() -> service.reserveParts(41L,new ReservePartsDTO(List.of(
                new ReservePartsDTO.Item("P1",1),new ReservePartsDTO.Item("P2",1)))))
                .isInstanceOfSatisfying(BusinessException.class,e -> assertThat(e.getStatus()).isEqualTo(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE));
        assertThat(remote.calls()).anySatisfy(c -> { assertThat(c.method()).isEqualTo("PATCH"); assertThat(c.uri()).isEqualTo("http://service-pieces-rechange/api/reservations/919/release"); });
        assertThat(r.getParts()).isEmpty();
    }

    @Test void reservePartsMapsUnknownPart404To404() {
        MaintenanceRequest r=request(MaintenanceStatus.ASSIGNED); when(requests.findById(41L)).thenReturn(Optional.of(r));
        when(usages.existsByMaintenanceRequestIdAndReservationStatus(41L,ReservationStatus.RESERVED)).thenReturn(false);
        remote.fail("GET","http://service-pieces-rechange/api/parts/reference/GONE",
                org.springframework.web.client.HttpClientErrorException.create(org.springframework.http.HttpStatus.NOT_FOUND,"missing",null,null,null));
        assertThatThrownBy(() -> service.reserveParts(41L,new ReservePartsDTO(List.of(new ReservePartsDTO.Item("GONE",1)))))
                .isInstanceOfSatisfying(BusinessException.class,e -> assertThat(e.getStatus()).isEqualTo(org.springframework.http.HttpStatus.NOT_FOUND));
    }

    @Test void reservePartsRejectsExistingReservedLinesWithoutCallingPartsService() {
        when(requests.findById(41L)).thenReturn(Optional.of(request(MaintenanceStatus.ASSIGNED)));
        when(usages.existsByMaintenanceRequestIdAndReservationStatus(41L,ReservationStatus.RESERVED)).thenReturn(true);
        assertThatThrownBy(() -> service.reserveParts(41L,new ReservePartsDTO(List.of(new ReservePartsDTO.Item("P",1)))))
                .isInstanceOfSatisfying(BusinessException.class,e -> assertThat(e.getStatus()).isEqualTo(org.springframework.http.HttpStatus.CONFLICT));
        assertThat(remote.calls()).isEmpty();
    }

    @Test void reservePartsReplacesPreviousPendingLinesOnShortage() {
        MaintenanceRequest r=request(MaintenanceStatus.WAITING_PART); PartUsage prior=new PartUsage(); prior.setPartReference("OLD");
        prior.setQuantity(4); prior.setReservationStatus(ReservationStatus.PENDING); prior.setMaintenanceRequest(r); r.getParts().add(prior);
        when(requests.findById(41L)).thenReturn(Optional.of(r));
        when(usages.existsByMaintenanceRequestIdAndReservationStatus(41L,ReservationStatus.RESERVED)).thenReturn(false);
        remote.respond("GET","http://service-pieces-rechange/api/parts/reference/NEW",Map.of("availableQuantity",0,"unitPrice",BigDecimal.TEN));
        assertThatThrownBy(() -> service.reserveParts(41L,new ReservePartsDTO(List.of(new ReservePartsDTO.Item("NEW",2)))))
                .isInstanceOf(BusinessException.class);
        assertThat(r.getParts()).singleElement().satisfies(p -> {
            assertThat(p.getPartReference()).isEqualTo("NEW"); assertThat(p.getReservationStatus()).isEqualTo(ReservationStatus.PENDING);
        });
    }
}
