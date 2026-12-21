package service;

import client.BuildingClient;
import client.LeakDetectionClient;
import client.PartClient;
import client.UserClient;
import dto.MaintenanceRequestResponseDTO;
import dto.MaintenanceWorkflowDTOs;
import entity.MaintenanceRequest;
import entity.enums.MaintenanceStatus;
import entity.enums.Priority;
import event.LeakAlertConfirmed;
import exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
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
class MaintenanceWorkflowServiceTest {
    @Mock MaintenanceRequestRepository requests;
    @Mock MaintenanceRequestService maintenanceService;
    @Mock LeakDetectionClient leaks;
    @Mock BuildingClient buildings;
    @Mock PartClient parts;
    @Mock UserClient users;
    MaintenanceWorkflowService workflow;
    private static final String LEAK="LEAK-1";

    @BeforeEach void setUp() {
        workflow=new MaintenanceWorkflowService(requests,maintenanceService,leaks,buildings,parts,users,
                new BigDecimal("45.00"),new BigDecimal("0.15"),new BigDecimal("0.30"),30);
    }
    private Map<String,Object> alert(String status,String severity) {
        return new HashMap<>(Map.of("status",status,"buildingId",7,"riskLevel",severity,"estimatedLossM3Day",8.5));
    }
    private Map<String,Object> building(String status,String name,String type) {
        return Map.of("id",7,"status",status,"name",name,"type",type);
    }
    private void stubNewAlert(String severity,Map<String,Object> building) {
        when(leaks.findById(LEAK)).thenReturn(alert("VERIFIED",severity)); when(buildings.findById(7L)).thenReturn(building);
        when(requests.findFirstByLeakDetectionIdAndStatusNotInOrderByIdAsc(eq(LEAK),anyList())).thenReturn(Optional.empty());
        when(requests.saveAndFlush(any())).thenAnswer(inv -> { MaintenanceRequest r=inv.getArgument(0); r.setId(101L); return r; });
        when(maintenanceService.getById(101L)).thenReturn(response(101L,Priority.valueOf(severity),MaintenanceStatus.OPEN,8.5));
    }
    private MaintenanceRequestResponseDTO response(Long id,Priority priority,MaintenanceStatus status,Double loss) {
        return new MaintenanceRequestResponseDTO(id,7L,LEAK,priority,status,LocalDate.now(),null,loss,BigDecimal.ZERO,BigDecimal.ZERO,List.of(),List.of());
    }

    @Test void fromAlertCreatesOpenRequestWithPrioritySlaLossAndHistory() {
        stubNewAlert("HIGH",building("ACTIVE","Résidence","OFFICE"));
        when(maintenanceService.assign(101L)).thenReturn(new dto.AssignmentDTOs.AssignmentResult(101L,5L,"A B","ASSIGNED"));
        MaintenanceRequestResponseDTO result=workflow.fromAlert(LEAK);
        assertThat(result.priority()).isEqualTo(Priority.HIGH);
        ArgumentCaptor<MaintenanceRequest> captor=ArgumentCaptor.forClass(MaintenanceRequest.class);
        verify(requests).saveAndFlush(captor.capture());
        MaintenanceRequest saved=captor.getValue();
        assertThat(saved.getScheduledDate()).isEqualTo(LocalDate.now().plusDays(1));
        assertThat(saved.getEstimatedLossM3Day()).isEqualTo(8.5); assertThat(saved.getStatus()).isEqualTo(MaintenanceStatus.OPEN);
        assertThat(saved.getHistory()).singleElement().satisfies(h -> {
            assertThat(h.getOldStatus()).isNull(); assertThat(h.getNewStatus()).isEqualTo(MaintenanceStatus.OPEN);
        });
    }

    @Test void fromAlertReturns404ForMissingAlertOrBuilding() {
        doThrow(new BusinessException(HttpStatus.NOT_FOUND,"missing")).when(leaks).findById(LEAK);
        assertThatThrownBy(() -> workflow.fromAlert(LEAK)).isInstanceOfSatisfying(BusinessException.class,e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
        doReturn(alert("VERIFIED","LOW")).when(leaks).findById(LEAK); when(buildings.findById(7L)).thenReturn(null);
        assertThatThrownBy(() -> workflow.fromAlert(LEAK)).isInstanceOfSatisfying(BusinessException.class,e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test void fromAlertRejectsUnverifiedAlertAndInactiveBuilding() {
        when(leaks.findById(LEAK)).thenReturn(alert("NEW","LOW"));
        assertThatThrownBy(() -> workflow.fromAlert(LEAK)).isInstanceOfSatisfying(BusinessException.class,e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY));
        when(leaks.findById(LEAK)).thenReturn(alert("VERIFIED","LOW")); when(buildings.findById(7L)).thenReturn(building("INACTIVE","Office","OFFICE"));
        assertThatThrownBy(() -> workflow.fromAlert(LEAK)).isInstanceOfSatisfying(BusinessException.class,e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY));
    }

    @Test void fromAlertConflictsWhenAnActiveRequestAlreadyUsesTheLeak() {
        when(leaks.findById(LEAK)).thenReturn(alert("VERIFIED","MEDIUM")); when(buildings.findById(7L)).thenReturn(building("ACTIVE","Office","OFFICE"));
        MaintenanceRequest existing=new MaintenanceRequest(); existing.setId(99L);
        when(requests.findFirstByLeakDetectionIdAndStatusNotInOrderByIdAsc(eq(LEAK),anyList())).thenReturn(Optional.of(existing));
        assertThatThrownBy(() -> workflow.fromAlert(LEAK)).isInstanceOfSatisfying(BusinessException.class,e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test void criticalBuildingRaisesPriorityOnceAndCriticalRemainsCritical() {
        stubNewAlert("HIGH",building("ACTIVE","Hôpital Central","PUBLIC_BUILDING"));
        when(requests.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(maintenanceService.assign(101L)).thenThrow(new BusinessException(HttpStatus.CONFLICT,"no technician"));
        workflow.fromAlert(LEAK);
        ArgumentCaptor<MaintenanceRequest> captor=ArgumentCaptor.forClass(MaintenanceRequest.class); verify(requests).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getPriority()).isEqualTo(Priority.CRITICAL);
        assertThat(captor.getValue().getScheduledDate()).isEqualTo(LocalDate.now());

        reset(requests,maintenanceService,leaks,buildings);
        stubNewAlert("CRITICAL",building("ACTIVE","Hôpital Central","PUBLIC_BUILDING"));
        when(requests.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(maintenanceService.assign(101L)).thenThrow(new BusinessException(HttpStatus.CONFLICT,"no technician"));
        workflow.fromAlert(LEAK);
        captor=ArgumentCaptor.forClass(MaintenanceRequest.class); verify(requests).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getPriority()).isEqualTo(Priority.CRITICAL);
    }

    @Test void fromAlertSucceedsWithOpenAndToReassignWhenNoTechnicianIsAvailable() {
        stubNewAlert("LOW",building("ACTIVE","Office","OFFICE"));
        when(requests.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(maintenanceService.assign(101L)).thenThrow(new BusinessException(HttpStatus.CONFLICT,"no technician"));
        workflow.fromAlert(LEAK);
        ArgumentCaptor<MaintenanceRequest> captor=ArgumentCaptor.forClass(MaintenanceRequest.class); verify(requests).save(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(MaintenanceStatus.OPEN); assertThat(captor.getValue().isToReassign()).isTrue();
    }

    @Test void eventIgnoresExistingActiveInterventionWithoutCallingRemoteClients() {
        when(requests.findFirstByLeakDetectionIdAndStatusNotInOrderByIdAsc(eq(LEAK),anyList())).thenReturn(Optional.of(new MaintenanceRequest()));
        assertThat(workflow.fromConfirmedEvent(new LeakAlertConfirmed(UUID.randomUUID(),LEAK,7L,"LOW",1.0))).isEmpty();
        verifyNoInteractions(leaks,buildings);
    }

    @Test void eventRecurrenceRaisesPriorityAndAnnotatesStatusHistory() {
        when(requests.findFirstByLeakDetectionIdAndStatusNotInOrderByIdAsc(eq(LEAK),anyList())).thenReturn(Optional.empty());
        when(leaks.findById(LEAK)).thenReturn(alert("VERIFIED","LOW")); when(buildings.findById(7L)).thenReturn(building("ACTIVE","Office","OFFICE"));
        when(requests.existsByBuildingIdAndCreatedAtAfter(eq(7L),any())).thenReturn(true);
        when(requests.saveAndFlush(any())).thenAnswer(inv -> { MaintenanceRequest r=inv.getArgument(0); r.setId(101L); return r; });
        when(requests.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(maintenanceService.assign(101L)).thenThrow(new BusinessException(HttpStatus.CONFLICT,"no technician"));
        when(maintenanceService.getById(101L)).thenReturn(response(101L,Priority.MEDIUM,MaintenanceStatus.OPEN,8.5));
        workflow.fromConfirmedEvent(new LeakAlertConfirmed(UUID.randomUUID(),LEAK,7L,"LOW",8.5));
        ArgumentCaptor<MaintenanceRequest> captor=ArgumentCaptor.forClass(MaintenanceRequest.class); verify(requests).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getPriority()).isEqualTo(Priority.MEDIUM);
        assertThat(captor.getValue().getHistory().get(0).getDescription()).containsIgnoringCase("récidive");
    }

    @Test void estimateCalculatesHighSurchargePartsAndTotalWithoutSaving() {
        MaintenanceRequest r=new MaintenanceRequest(); r.setId(5L); r.setBuildingId(7L); r.setPriority(Priority.HIGH); r.setScheduledDate(LocalDate.now().plusDays(3));
        when(requests.findById(5L)).thenReturn(Optional.of(r)); when(buildings.findById(7L)).thenReturn(building("ACTIVE","Office","OFFICE"));
        when(parts.findByReference("PIPE-20")).thenReturn(Map.of("unitPrice",new BigDecimal("10"),"quantityInStock",10,"reservedQuantity",0));
        when(users.availableTechnicians()).thenReturn(List.of(Map.of("id",1L)));
        var result=workflow.estimate(5L,new MaintenanceWorkflowDTOs.EstimateRequest(List.of(new MaintenanceWorkflowDTOs.EstimateRequest.Part("PIPE-20",2)),3.0));
        assertThat(result.laborCost()).isEqualByComparingTo("155.25"); assertThat(result.urgencySurcharge()).isEqualByComparingTo("20.25");
        assertThat(result.partsCost()).isEqualByComparingTo("20.00"); assertThat(result.total()).isEqualByComparingTo("175.25");
        assertThat(result.slaBreached()).isFalse(); verify(requests,never()).save(any()); verify(requests,never()).saveAndFlush(any());
    }

    @Test void estimateCalculatesCriticalSurchargeAndSlaBreachAndWarnsOnOutOfStock() {
        MaintenanceRequest r=new MaintenanceRequest(); r.setId(5L); r.setBuildingId(7L); r.setPriority(Priority.CRITICAL); r.setScheduledDate(LocalDate.now());
        when(requests.findById(5L)).thenReturn(Optional.of(r)); when(buildings.findById(7L)).thenReturn(building("ACTIVE","Office","OFFICE"));
        when(parts.findByReference("P")).thenReturn(Map.of("unitPrice",new BigDecimal("2"),"quantityInStock",1,"reservedQuantity",1,"substitutions",List.of("P2")));
        when(users.availableTechnicians()).thenReturn(List.of(Map.of("id",1L)));
        var result=workflow.estimate(5L,new MaintenanceWorkflowDTOs.EstimateRequest(List.of(new MaintenanceWorkflowDTOs.EstimateRequest.Part("P",2)),16.0));
        assertThat(result.laborCost()).isEqualByComparingTo("936.00"); assertThat(result.urgencySurcharge()).isEqualByComparingTo("216.00");
        assertThat(result.total()).isEqualByComparingTo("940.00"); assertThat(result.slaBreached()).isTrue();
        assertThat(result.warnings()).anySatisfy(w -> { assertThat(w.code()).isEqualTo("PART_OUT_OF_STOCK"); assertThat(w.substitutions()).contains("P2"); });
    }

    @Test void estimateDegradesForBuildingOutageButReturns503ForPartsOrUsersOutage() {
        MaintenanceRequest r=new MaintenanceRequest(); r.setId(5L); r.setBuildingId(7L); r.setPriority(Priority.LOW); r.setScheduledDate(LocalDate.now().plusDays(2));
        when(requests.findById(5L)).thenReturn(Optional.of(r)); when(buildings.findById(7L)).thenThrow(new BusinessException(HttpStatus.SERVICE_UNAVAILABLE,"offline"));
        when(users.availableTechnicians()).thenReturn(List.of(Map.of("id",1L)));
        var result=workflow.estimate(5L,new MaintenanceWorkflowDTOs.EstimateRequest(List.of(),2.0));
        assertThat(result.laborCost()).isEqualByComparingTo("90.00"); assertThat(result.warnings()).anySatisfy(w -> assertThat(w.code()).isEqualTo("BUILDING_SERVICE_UNAVAILABLE"));
        doThrow(new BusinessException(HttpStatus.SERVICE_UNAVAILABLE,"offline")).when(parts).findByReference("P");
        assertThatThrownBy(() -> workflow.estimate(5L,new MaintenanceWorkflowDTOs.EstimateRequest(List.of(new MaintenanceWorkflowDTOs.EstimateRequest.Part("P",1)),1.0)))
                .isInstanceOfSatisfying(BusinessException.class,e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
        doReturn(Map.of("unitPrice",BigDecimal.ONE,"quantityInStock",1,"reservedQuantity",0)).when(parts).findByReference("P");
        when(users.availableTechnicians()).thenThrow(new BusinessException(HttpStatus.SERVICE_UNAVAILABLE,"offline"));
        assertThatThrownBy(() -> workflow.estimate(5L,new MaintenanceWorkflowDTOs.EstimateRequest(List.of(new MaintenanceWorkflowDTOs.EstimateRequest.Part("P",1)),1.0)))
                .isInstanceOfSatisfying(BusinessException.class,e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
        verify(requests,never()).save(any());
    }
}
