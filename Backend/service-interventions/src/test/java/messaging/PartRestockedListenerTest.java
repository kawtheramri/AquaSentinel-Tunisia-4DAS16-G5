package messaging;

import dto.ReservePartsDTO;
import entity.EventReceipt;
import entity.MaintenanceRequest;
import entity.PartUsage;
import entity.TechnicianAssignment;
import entity.enums.MaintenanceStatus;
import entity.enums.Priority;
import entity.enums.ReservationStatus;
import event.InterventionReadyToStart;
import event.PartRestocked;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import repository.EventReceiptRepository;
import repository.MaintenanceRequestRepository;
import service.MaintenanceRequestService;
import exception.BusinessException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PartRestockedListenerTest {
    @Mock EventReceiptRepository receipts;
    @Mock MaintenanceRequestRepository requests;
    @Mock MaintenanceRequestService maintenanceService;
    @Mock RabbitEventPublisher publisher;
    PartRestockedListener listener;
    private final String reference="PIPE-20";
    @BeforeEach void setUp() { listener=new PartRestockedListener(receipts,requests,maintenanceService,publisher); }

    private MaintenanceRequest waiting(long id,Priority priority,LocalDateTime createdAt,int quantity) {
        MaintenanceRequest r=new MaintenanceRequest(); r.setId(id); r.setBuildingId(7L); r.setPriority(priority);
        r.setStatus(MaintenanceStatus.WAITING_PART); r.setCreatedAt(createdAt); r.setScheduledDate(LocalDate.now().plusDays(1));
        PartUsage p=new PartUsage(); p.setPartReference(reference); p.setQuantity(quantity); p.setUnitPrice(new BigDecimal("5.00"));
        p.setReservationStatus(ReservationStatus.PENDING); p.setMaintenanceRequest(r); r.getParts().add(p);
        TechnicianAssignment a=new TechnicianAssignment(); a.setTechnicianId(id+100); a.setMaintenanceRequest(r); r.getAssignments().add(a);
        return r;
    }
    private void setAvailableStub(MaintenanceRequest... candidates) {
        when(requests.findById(anyLong())).thenAnswer(i -> Arrays.stream(candidates).filter(r -> r.getId().equals(i.getArgument(0))).findFirst());
        when(requests.save(any())).thenAnswer(i -> i.getArgument(0));
        doAnswer(inv -> {
            Long id=inv.getArgument(0); MaintenanceRequest r=Arrays.stream(candidates).filter(c -> c.getId().equals(id)).findFirst().orElseThrow();
            ReservePartsDTO dto=inv.getArgument(1);
            assertThat(dto.parts()).isNotEmpty();
            r.getParts().stream().filter(p -> p.getReservationStatus()==ReservationStatus.PENDING).forEach(p -> p.setReservationStatus(ReservationStatus.RESERVED));
            r.setPartsCost(dto.parts().stream().map(p -> BigDecimal.valueOf(p.quantity()).multiply(new BigDecimal("5.00"))).reduce(BigDecimal.ZERO,BigDecimal::add));
            r.setStatus(MaintenanceStatus.ASSIGNED);
            return null;
        }).when(maintenanceService).reserveParts(anyLong(),any(ReservePartsDTO.class));
    }
    private void noReceipt(PartRestocked e) { when(receipts.existsByEventIdAndConsumer(e.eventId().toString(),"part-restocked")).thenReturn(false); }

    @Test void candidatesAreReservedByPriorityThenAgeAndReadyEventsContainTechnicians() {
        LocalDateTime now=LocalDateTime.now();
        MaintenanceRequest newerHigh=waiting(3,Priority.HIGH,now,1);
        MaintenanceRequest olderHigh=waiting(2,Priority.HIGH,now.minusDays(1),1);
        MaintenanceRequest critical=waiting(1,Priority.CRITICAL,now.minusHours(1),1);
        when(requests.findDistinctByStatusAndParts_PartReferenceAndParts_ReservationStatus(MaintenanceStatus.WAITING_PART,reference,ReservationStatus.PENDING))
                .thenReturn(new ArrayList<>(List.of(newerHigh,olderHigh,critical)));
        setAvailableStub(newerHigh,olderHigh,critical);
        PartRestocked e=new PartRestocked(UUID.randomUUID(),reference,3); noReceipt(e);
        listener.consume(e);
        InOrder order=inOrder(maintenanceService);
        order.verify(maintenanceService).reserveParts(eq(1L),any(ReservePartsDTO.class));
        order.verify(maintenanceService).reserveParts(eq(2L),any(ReservePartsDTO.class));
        order.verify(maintenanceService).reserveParts(eq(3L),any(ReservePartsDTO.class));
        assertThat(critical.getParts().get(0).getReservationStatus()).isEqualTo(ReservationStatus.RESERVED);
        assertThat(critical.getStatus()).isEqualTo(MaintenanceStatus.ASSIGNED); assertThat(critical.getPartsCost()).isEqualByComparingTo("5.00");
        assertThat(critical.getHistory()).anySatisfy(h -> assertThat(h.getDescription()).contains("Pièces disponibles"));
        ArgumentCaptor<InterventionReadyToStart> ready=ArgumentCaptor.forClass(InterventionReadyToStart.class);
        verify(publisher,times(3)).publish(eq("intervention.ready"),ready.capture());
        assertThat(ready.getAllValues().get(0).maintenanceRequestId()).isEqualTo(1L);
        assertThat(ready.getAllValues().get(0).technicianIds()).containsExactly(101L);
        assertThat(ready.getAllValues().get(0).scheduledDate()).isEqualTo(critical.getScheduledDate());
        verify(receipts).save(any(EventReceipt.class));
    }

    @Test void insufficientQuantityLeavesRequestWaitingAndContinuesToNextCandidate() {
        MaintenanceRequest tooLarge=waiting(1,Priority.CRITICAL,LocalDateTime.now().minusDays(1),3);
        MaintenanceRequest fits=waiting(2,Priority.HIGH,LocalDateTime.now(),2);
        when(requests.findDistinctByStatusAndParts_PartReferenceAndParts_ReservationStatus(MaintenanceStatus.WAITING_PART,reference,ReservationStatus.PENDING))
                .thenReturn(new ArrayList<>(List.of(tooLarge,fits)));
        setAvailableStub(tooLarge,fits);
        PartRestocked e=new PartRestocked(UUID.randomUUID(),reference,2); noReceipt(e);
        listener.consume(e);
        verify(maintenanceService,times(1)).reserveParts(eq(2L),any(ReservePartsDTO.class));
        verify(maintenanceService,never()).reserveParts(eq(1L),any(ReservePartsDTO.class));
        assertThat(tooLarge.getStatus()).isEqualTo(MaintenanceStatus.WAITING_PART);
        assertThat(tooLarge.getParts().get(0).getReservationStatus()).isEqualTo(ReservationStatus.PENDING);
        assertThat(fits.getStatus()).isEqualTo(MaintenanceStatus.ASSIGNED);
    }

    @Test void duplicateEventIdIsIgnored() {
        PartRestocked e=new PartRestocked(UUID.randomUUID(),reference,10);
        when(receipts.existsByEventIdAndConsumer(e.eventId().toString(),"part-restocked")).thenReturn(true);
        listener.consume(e);
        verifyNoInteractions(requests,maintenanceService,publisher); verify(receipts,never()).save(any());
    }

    @Test void noWaitingRequestsCausesNoReservationOrPublication() {
        PartRestocked e=new PartRestocked(UUID.randomUUID(),reference,10); noReceipt(e);
        when(requests.findDistinctByStatusAndParts_PartReferenceAndParts_ReservationStatus(MaintenanceStatus.WAITING_PART,reference,ReservationStatus.PENDING))
                .thenReturn(List.of());
        listener.consume(e);
        verifyNoInteractions(maintenanceService,publisher); verify(receipts).save(any(EventReceipt.class));
    }

    @Test void failedBusinessReservationContinuesToNextRequest() {
        MaintenanceRequest first=waiting(1,Priority.CRITICAL,LocalDateTime.now().minusDays(1),1);
        MaintenanceRequest second=waiting(2,Priority.HIGH,LocalDateTime.now(),1);
        when(requests.findDistinctByStatusAndParts_PartReferenceAndParts_ReservationStatus(MaintenanceStatus.WAITING_PART,reference,ReservationStatus.PENDING))
                .thenReturn(new ArrayList<>(List.of(first,second)));
        when(maintenanceService.reserveParts(eq(1L),any(ReservePartsDTO.class))).thenThrow(new BusinessException(HttpStatus.CONFLICT,"still unavailable"));
        doAnswer(inv -> { second.getParts().get(0).setReservationStatus(ReservationStatus.RESERVED); second.setStatus(MaintenanceStatus.ASSIGNED); return null; })
                .when(maintenanceService).reserveParts(eq(2L),any(ReservePartsDTO.class));
        when(requests.findById(2L)).thenReturn(Optional.of(second)); when(requests.save(any())).thenAnswer(i -> i.getArgument(0));
        PartRestocked e=new PartRestocked(UUID.randomUUID(),reference,2); noReceipt(e);
        assertThatCode(() -> listener.consume(e)).doesNotThrowAnyException();
        assertThat(first.getStatus()).isEqualTo(MaintenanceStatus.WAITING_PART);
        verify(maintenanceService).reserveParts(eq(2L),any(ReservePartsDTO.class));
    }
}
