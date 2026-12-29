package service;

import dto.CompleteInterventionDTO;
import dto.MaintenanceRequestResponseDTO;
import entity.InterventionReport;
import entity.MaintenanceRequest;
import entity.PartUsage;
import entity.enums.MaintenanceStatus;
import entity.enums.Priority;
import entity.enums.ReservationStatus;
import event.InterventionCompleted;
import event.MaintenanceStatusChanged;
import exception.BusinessException;
import exception.ResourceNotFoundException;
import messaging.RabbitEventPublisher;
import messaging.RabbitMqConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import repository.MaintenanceRequestRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InterventionCompletionServiceTest {
    @Mock MaintenanceRequestRepository requests;
    @Mock MaintenanceRequestService maintenanceService;
    @Mock RabbitEventPublisher publisher;
    InterventionCompletionService service;
    @BeforeEach void setUp() { service=new InterventionCompletionService(requests,maintenanceService,publisher,new InterventionMetrics(new io.micrometer.core.instrument.simple.SimpleMeterRegistry())); }
    private MaintenanceRequest request() {
        MaintenanceRequest r=new MaintenanceRequest(); r.setId(22L); r.setBuildingId(8L); r.setLeakDetectionId("L-22");
        r.setStatus(MaintenanceStatus.IN_PROGRESS); r.setPriority(Priority.HIGH); r.setScheduledDate(LocalDate.now()); return r;
    }
    private CompleteInterventionDTO dto(CompleteInterventionDTO.Result result,BigDecimal labor) {
        return new CompleteInterventionDTO(result,2.5,"repair notes",labor);
    }

    @Test void completeConsumesReservedPartsRecalculatesAndPublishesCorrectEvent() {
        MaintenanceRequest r=request(); PartUsage reserved=part("VALVE",2,"7.50",ReservationStatus.RESERVED,r);
        PartUsage pending=part("FILTER",9,"1.00",ReservationStatus.PENDING,r); r.getParts().addAll(List.of(reserved,pending)); r.setPartsCost(BigDecimal.ZERO);
        when(requests.findById(22L)).thenReturn(Optional.of(r)); when(requests.save(any())).thenAnswer(i -> i.getArgument(0));
        when(maintenanceService.getById(22L)).thenReturn(new MaintenanceRequestResponseDTO(22L,8L,"L-22",Priority.HIGH,
                MaintenanceStatus.COMPLETED,LocalDate.now(),null,null,new BigDecimal("123.45"),new BigDecimal("15.00"),List.of(),List.of()));

        service.complete(22L,dto(CompleteInterventionDTO.Result.SUCCESS,new BigDecimal("123.45")));

        assertThat(r.getStatus()).isEqualTo(MaintenanceStatus.COMPLETED); assertThat(r.getCompletedAt()).isNotNull();
        assertThat(r.getLaborCost()).isEqualByComparingTo("123.45"); assertThat(r.getPartsCost()).isEqualByComparingTo("15.00");
        assertThat(reserved.getReservationStatus()).isEqualTo(ReservationStatus.CONSUMED);
        assertThat(pending.getReservationStatus()).isEqualTo(ReservationStatus.PENDING);
        assertThat(r.getReport()).isInstanceOf(InterventionReport.class);
        assertThat(r.getReport().getSummary()).contains("SUCCESS"); assertThat(r.getReport().getWorkDone()).isEqualTo("repair notes");
        assertThat(r.getReport().getDurationHours()).isEqualTo(2.5);
        assertThat(r.getHistory()).singleElement().satisfies(h -> assertThat(h.getNewStatus()).isEqualTo(MaintenanceStatus.COMPLETED));
        InOrder order=inOrder(requests,publisher);
        order.verify(requests).save(r); order.verify(publisher).publish(eq("intervention.completed"),any(InterventionCompleted.class));
        ArgumentCaptor<InterventionCompleted> event=ArgumentCaptor.forClass(InterventionCompleted.class);
        verify(publisher).publish(eq("intervention.completed"),event.capture());
        assertThat(event.getValue().maintenanceRequestId()).isEqualTo(22L); assertThat(event.getValue().buildingId()).isEqualTo(8L);
        assertThat(event.getValue().leakDetectionId()).isEqualTo("L-22"); assertThat(event.getValue().result()).isEqualTo("SUCCESS");
        assertThat(event.getValue().parts()).containsExactly(new InterventionCompleted.ConsumedPart("VALVE",2));
        assertThat(event.getValue().completedAt()).isEqualTo(r.getCompletedAt()); assertThat(event.getValue().eventId()).isNotNull();
        ArgumentCaptor<MaintenanceStatusChanged> statusEvent=ArgumentCaptor.forClass(MaintenanceStatusChanged.class);
        verify(publisher).publishWithoutTypeId(eq(RabbitMqConfig.MAINTENANCE_STATUS_CHANGED_ROUTING_KEY),statusEvent.capture());
        assertThat(statusEvent.getValue().eventId()).isNotBlank();
        assertThat(statusEvent.getValue().maintenanceRequestId()).isEqualTo(22L);
        assertThat(statusEvent.getValue().oldStatus()).isEqualTo("IN_PROGRESS");
        assertThat(statusEvent.getValue().newStatus()).isEqualTo("COMPLETED");
        assertThat(statusEvent.getValue().changedAt()).isEqualTo(r.getCompletedAt());
        assertThat(statusEvent.getValue().partsUsed()).containsExactly(new MaintenanceStatusChanged.PartUsage("VALVE",2));
    }

    @Test void completeRejectsStatusOtherThanInProgress() {
        MaintenanceRequest r=request(); r.setStatus(MaintenanceStatus.ASSIGNED); when(requests.findById(22L)).thenReturn(Optional.of(r));
        assertThatThrownBy(() -> service.complete(22L,dto(CompleteInterventionDTO.Result.SUCCESS,null)))
                .isInstanceOfSatisfying(BusinessException.class,e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.CONFLICT));
        verifyNoInteractions(publisher);
    }

    @Test void completeReturns404WhenRequestIsMissing() {
        when(requests.findById(22L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.complete(22L,dto(CompleteInterventionDTO.Result.SUCCESS,null))).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test void failedCompletionCreatesOpenFollowUpWithRaisedPriorityAndOriginInHistory() {
        MaintenanceRequest r=request(); when(requests.findById(22L)).thenReturn(Optional.of(r));
        when(requests.save(any())).thenAnswer(i -> i.getArgument(0));
        when(maintenanceService.getById(22L)).thenReturn(new MaintenanceRequestResponseDTO(22L,8L,"L-22",Priority.HIGH,
                MaintenanceStatus.COMPLETED,LocalDate.now(),null,null,BigDecimal.ZERO,BigDecimal.ZERO,List.of(),List.of()));
        service.complete(22L,dto(CompleteInterventionDTO.Result.FAILED,null));
        ArgumentCaptor<MaintenanceRequest> saved=ArgumentCaptor.forClass(MaintenanceRequest.class); verify(requests,times(2)).save(saved.capture());
        MaintenanceRequest followUp=saved.getAllValues().get(1);
        assertThat(followUp.getStatus()).isEqualTo(MaintenanceStatus.OPEN); assertThat(followUp.getPriority()).isEqualTo(Priority.CRITICAL);
        assertThat(followUp.getBuildingId()).isEqualTo(8L);
        assertThat(followUp.getHistory()).singleElement().satisfies(h -> assertThat(h.getDescription()).contains("#22"));
        verify(publisher).publish(eq("intervention.completed"),any(InterventionCompleted.class));
        verify(publisher).publishWithoutTypeId(eq(RabbitMqConfig.MAINTENANCE_STATUS_CHANGED_ROUTING_KEY),any(MaintenanceStatusChanged.class));
    }

    @Test void cancelTransitionsToCancelledAndPublishesMaintenanceStatusChanged() {
        MaintenanceRequest r=request(); r.setStatus(MaintenanceStatus.ASSIGNED);
        when(requests.findById(22L)).thenReturn(Optional.of(r));
        when(requests.save(any())).thenAnswer(i -> i.getArgument(0));
        when(maintenanceService.getById(22L)).thenReturn(new MaintenanceRequestResponseDTO(22L,8L,"L-22",Priority.HIGH,
                MaintenanceStatus.CANCELLED,LocalDate.now(),null,null,BigDecimal.ZERO,BigDecimal.ZERO,List.of(),List.of()));

        service.cancel(22L,"Demande client");

        assertThat(r.getStatus()).isEqualTo(MaintenanceStatus.CANCELLED);
        assertThat(r.getHistory()).singleElement().satisfies(h -> {
            assertThat(h.getOldStatus()).isEqualTo(MaintenanceStatus.ASSIGNED);
            assertThat(h.getNewStatus()).isEqualTo(MaintenanceStatus.CANCELLED);
            assertThat(h.getDescription()).isEqualTo("Annulation: Demande client");
        });
        InOrder order=inOrder(requests,publisher);
        order.verify(requests).save(r);
        ArgumentCaptor<MaintenanceStatusChanged> statusEvent=ArgumentCaptor.forClass(MaintenanceStatusChanged.class);
        order.verify(publisher).publishWithoutTypeId(eq(RabbitMqConfig.MAINTENANCE_STATUS_CHANGED_ROUTING_KEY),statusEvent.capture());
        assertThat(statusEvent.getValue().eventId()).isNotBlank();
        assertThat(statusEvent.getValue().maintenanceRequestId()).isEqualTo(22L);
        assertThat(statusEvent.getValue().oldStatus()).isEqualTo("ASSIGNED");
        assertThat(statusEvent.getValue().newStatus()).isEqualTo("CANCELLED");
        assertThat(statusEvent.getValue().changedAt()).isNotNull();
        assertThat(statusEvent.getValue().partsUsed()).isEmpty();
    }

    @Test void cancelRejectsCompletedOrAlreadyCancelledRequests() {
        MaintenanceRequest completed=request(); completed.setStatus(MaintenanceStatus.COMPLETED);
        when(requests.findById(22L)).thenReturn(Optional.of(completed));
        assertThatThrownBy(() -> service.cancel(22L,"dup"))
                .isInstanceOfSatisfying(BusinessException.class,e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.CONFLICT));

        MaintenanceRequest cancelled=request(); cancelled.setStatus(MaintenanceStatus.CANCELLED);
        when(requests.findById(22L)).thenReturn(Optional.of(cancelled));
        assertThatThrownBy(() -> service.cancel(22L,"dup"))
                .isInstanceOfSatisfying(BusinessException.class,e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.CONFLICT));
        verifyNoInteractions(publisher);
    }

    private PartUsage part(String ref,int quantity,String price,ReservationStatus status,MaintenanceRequest r) {
        PartUsage p=new PartUsage(); p.setPartReference(ref); p.setQuantity(quantity); p.setUnitPrice(new BigDecimal(price));
        p.setReservationStatus(status); p.setMaintenanceRequest(r); return p;
    }
}
