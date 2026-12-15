package service;

import client.BuildingClient;
import client.LeakDetectionClient;
import client.PartClient;
import client.UserClient;
import dto.MaintenanceRequestResponseDTO;
import dto.MaintenanceWorkflowDTOs;
import event.LeakAlertConfirmed;
import entity.MaintenanceRequest;
import entity.StatusHistory;
import entity.enums.MaintenanceStatus;
import entity.enums.Priority;
import exception.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import repository.MaintenanceRequestRepository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Service
@Transactional
public class MaintenanceWorkflowService {
    private static final Logger log=LoggerFactory.getLogger(MaintenanceWorkflowService.class);
    private final MaintenanceRequestRepository requests;
    private final MaintenanceRequestService maintenanceService;
    private final LeakDetectionClient leakClient;
    private final BuildingClient buildingClient;
    private final PartClient partClient;
    private final UserClient userClient;
    private final BigDecimal hourlyRate;
    private final BigDecimal highSurcharge;
    private final BigDecimal criticalSurcharge;
    private final int recurrenceWindowDays;

    public MaintenanceWorkflowService(MaintenanceRequestRepository requests, MaintenanceRequestService maintenanceService,
            LeakDetectionClient leakClient, BuildingClient buildingClient, PartClient partClient, UserClient userClient,
            @Value("${interventions.hourly-rate:45.00}") BigDecimal hourlyRate,
            @Value("${interventions.urgency-surcharge.high:0.15}") BigDecimal highSurcharge,
            @Value("${interventions.urgency-surcharge.critical:0.30}") BigDecimal criticalSurcharge,
            @Value("${interventions.recurrence-window-days:30}") int recurrenceWindowDays) {
        this.requests=requests; this.maintenanceService=maintenanceService; this.leakClient=leakClient;
        this.buildingClient=buildingClient; this.partClient=partClient; this.userClient=userClient; this.hourlyRate=hourlyRate;
        this.highSurcharge=highSurcharge; this.criticalSurcharge=criticalSurcharge; this.recurrenceWindowDays=recurrenceWindowDays;
    }

    @Transactional(noRollbackFor = BusinessException.class)
    public MaintenanceRequestResponseDTO fromAlert(String leakId) {
        Map<String,Object> alert=leakClient.findById(leakId);
        if (alert == null) throw new BusinessException(HttpStatus.NOT_FOUND, "Alerte inconnue: " + leakId);
        if (!"VERIFIED".equalsIgnoreCase(String.valueOf(alert.get("status"))))
            throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "L'alerte doit être confirmée");
        return createFromConfirmedAlert(leakId, alert, false, null, null, null);
    }

    @Transactional(noRollbackFor = BusinessException.class)
    public Optional<MaintenanceRequestResponseDTO> fromConfirmedEvent(LeakAlertConfirmed event) {
        MaintenanceRequest active=requests.findFirstByLeakDetectionIdAndStatusNotInOrderByIdAsc(event.leakDetectionId(),
                List.of(MaintenanceStatus.COMPLETED, MaintenanceStatus.CANCELLED)).orElse(null);
        if (active!=null) {
            log.info("Alerte {} déjà traitée par l'intervention {}", event.leakDetectionId(), active.getId());
            return Optional.empty();
        }
        Map<String,Object> alert=leakClient.findById(event.leakDetectionId());
        if (alert == null) throw new BusinessException(HttpStatus.NOT_FOUND, "Alerte inconnue: " + event.leakDetectionId());
        if (!"VERIFIED".equalsIgnoreCase(String.valueOf(alert.get("status"))))
            throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "L'alerte doit être confirmée");
        try {
            return Optional.ofNullable(createFromConfirmedAlert(event.leakDetectionId(), alert, true,
                    event.buildingId(), event.severity(), event.estimatedLossM3Day()));
        } catch (BusinessException ex) {
            if (ex.getStatus().is5xxServerError()) org.springframework.transaction.interceptor.TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            throw ex;
        }
    }

    private MaintenanceRequestResponseDTO createFromConfirmedAlert(String leakId, Map<String,Object> alert,
            boolean ignoreExisting, Long eventBuildingId, String eventSeverity, Double eventLoss) {
        Long buildingId=eventBuildingId != null ? eventBuildingId : longValue(alert.get("buildingId"));
        Map<String,Object> building=buildingClient.findById(buildingId);
        if (building == null) throw new BusinessException(HttpStatus.NOT_FOUND, "Bâtiment inconnu: " + buildingId);
        if (!"ACTIVE".equalsIgnoreCase(String.valueOf(building.get("status"))))
            throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "Le bâtiment est inactif");
        MaintenanceRequest existing=requests.findFirstByLeakDetectionIdAndStatusNotInOrderByIdAsc(leakId,
                List.of(MaintenanceStatus.COMPLETED, MaintenanceStatus.CANCELLED)).orElse(null);
        if (existing != null && ignoreExisting) { log.info("Alerte {} déjà traitée par l'intervention {}", leakId, existing.getId()); return null; }
        if (existing != null) throw new BusinessException(HttpStatus.CONFLICT,
                "Une intervention active existe déjà", Map.of("maintenanceRequestId", existing.getId()));

        Priority priority=priority(eventSeverity != null ? eventSeverity : alert.get("riskLevel"));
        if (isCriticalBuilding(building)) priority=raise(priority);
        boolean recurrence=ignoreExisting && requests.existsByBuildingIdAndCreatedAtAfter(buildingId, LocalDateTime.now().minusDays(recurrenceWindowDays));
        if (recurrence) priority=raise(priority);
        MaintenanceRequest request=new MaintenanceRequest();
        request.setBuildingId(buildingId); request.setLeakDetectionId(leakId); request.setPriority(priority);
        request.setEstimatedLossM3Day(eventLoss != null ? eventLoss : decimalDouble(alert.get("estimatedLossM3Day")));
        request.setScheduledDate(LocalDate.now().plusDays(slaDays(priority)));
        request.setStatus(MaintenanceStatus.OPEN);
        appendInitialHistory(request);
        if (recurrence) request.getHistory().get(0).setDescription("Récidive: intervention récente sur ce bâtiment; priorité relevée.");
        request=requests.saveAndFlush(request);
        try { maintenanceService.assign(request.getId()); }
        catch (BusinessException ex) {
            if (ex.getStatus() != HttpStatus.CONFLICT) throw ex;
            request.setToReassign(true);
            request=requests.save(request);
        }
        return maintenanceService.getById(request.getId());
    }

    @Transactional(readOnly = true, noRollbackFor = BusinessException.class)
    public MaintenanceWorkflowDTOs.EstimateResponse estimate(Long id, MaintenanceWorkflowDTOs.EstimateRequest input) {
        MaintenanceRequest request=requests.findById(id).orElseThrow(() -> new exception.ResourceNotFoundException("MaintenanceRequest " + id + " introuvable"));
        List<MaintenanceWorkflowDTOs.Warning> warnings=new ArrayList<>();
        double factor=1.0;
        try {
            Map<String,Object> building=buildingClient.findById(request.getBuildingId());
            if (building == null) throw new IllegalStateException("Bâtiment absent de la réponse GraphQL");
            // Le schéma GraphQL actuel ne publie aucun champ d'accessibilité ni coefficient.
            warnings.add(new MaintenanceWorkflowDTOs.Warning("ACCESSIBILITY_FACTOR_UNAVAILABLE",
                    "Le service bâtiments ne fournit pas de facteur d'accessibilité; facteur 1 appliqué.", null, List.of()));
        } catch (BusinessException ex) {
            if (ex.getStatus() != HttpStatus.SERVICE_UNAVAILABLE) throw ex;
            warnings.add(new MaintenanceWorkflowDTOs.Warning("BUILDING_SERVICE_UNAVAILABLE",
                    "Accessibilité indisponible; facteur 1 appliqué.", null, List.of()));
        }

        List<MaintenanceWorkflowDTOs.EstimateRequest.Part> parts=input == null || input.parts() == null ? List.of() : input.parts();
        BigDecimal partsCost=BigDecimal.ZERO;
        for (MaintenanceWorkflowDTOs.EstimateRequest.Part item : parts) {
            Map<String,Object> part=getPart(item.partReference());
            if (part == null) {
                warnings.add(new MaintenanceWorkflowDTOs.Warning("PART_NOT_FOUND", "Pièce inconnue: " + item.partReference(), item.partReference(), List.of()));
                continue;
            }
            BigDecimal price=bigDecimal(part.get("unitPrice"));
            int available=intValue(part.getOrDefault("availableQuantity", intValue(part.get("quantityInStock"))-intValue(part.get("reservedQuantity"))));
            partsCost=partsCost.add(price.multiply(BigDecimal.valueOf(item.quantity())));
            if (available < item.quantity()) {
                List<String> substitutes=stringList(part.getOrDefault("substitutions", part.getOrDefault("substituteReferences", part.get("substitutes"))));
                warnings.add(new MaintenanceWorkflowDTOs.Warning("PART_OUT_OF_STOCK",
                        "Stock insuffisant pour " + item.partReference() + " (disponible=" + Math.max(available,0) + ").",
                        item.partReference(), substitutes));
            }
        }

        int availableTechs=getAvailableTechnicianCount();
        LocalDate earliest=availableTechs > 0 ? LocalDate.now() : null;
        if (earliest == null) warnings.add(new MaintenanceWorkflowDTOs.Warning("NO_TECHNICIAN_AVAILABLE",
                "Aucun technicien actuellement disponible.", null, List.of()));
        double hours=(input == null || input.estimatedHours() == null ? 0.0 : input.estimatedHours())*factor;
        BigDecimal base=hourlyRate.multiply(BigDecimal.valueOf(hours)).setScale(2, RoundingMode.HALF_UP);
        BigDecimal rate=request.getPriority()==Priority.CRITICAL ? criticalSurcharge : request.getPriority()==Priority.HIGH ? highSurcharge : BigDecimal.ZERO;
        BigDecimal surcharge=base.multiply(rate).setScale(2, RoundingMode.HALF_UP);
        BigDecimal labor=base.add(surcharge);
        boolean slaBreached=earliest == null || request.getScheduledDate() != null && earliest.plusDays((long)Math.ceil(hours/8.0)).isAfter(request.getScheduledDate());
        return new MaintenanceWorkflowDTOs.EstimateResponse(labor, partsCost, surcharge, labor.add(partsCost), earliest, slaBreached, warnings);
    }

    @SuppressWarnings("unchecked")
    private Map<String,Object> getPart(String reference) {
        return partClient.findByReference(reference);
    }

    private int getAvailableTechnicianCount() {
        return userClient.availableTechnicians().size();
    }
    private void appendInitialHistory(MaintenanceRequest r) {
        StatusHistory h=new StatusHistory(); h.setOldStatus(null); h.setNewStatus(MaintenanceStatus.OPEN);
        h.setChangedAt(LocalDateTime.now()); h.setMaintenanceRequest(r); r.getHistory().add(h);
    }
    private Priority priority(Object value) {
        try { return Priority.valueOf(String.valueOf(value).toUpperCase()); }
        catch (RuntimeException ex) { throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "Sévérité d'alerte inconnue"); }
    }
    private Priority raise(Priority p) { return switch (p) { case LOW -> Priority.MEDIUM; case MEDIUM -> Priority.HIGH; case HIGH, CRITICAL -> Priority.CRITICAL; }; }
    private int slaDays(Priority p) { return switch (p) { case CRITICAL -> 0; case HIGH -> 1; case MEDIUM -> 3; case LOW -> 7; }; }
    private boolean isCriticalBuilding(Map<String,Object> b) {
        String type=String.valueOf(b.get("type")).toLowerCase(), name=String.valueOf(b.get("name")).toLowerCase();
        return type.contains("hospital") || type.contains("school") || name.contains("hôpital") || name.contains("hopital") || name.contains("école") || name.contains("ecole") || name.contains("school");
    }
    private Long longValue(Object v) { try { return v==null ? null : Long.valueOf(v.toString()); } catch (NumberFormatException ex) { throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "buildingId d'alerte invalide"); } }
    private Double decimalDouble(Object v) { return v instanceof Number n ? n.doubleValue() : null; }
    private BigDecimal bigDecimal(Object v) { if (v==null) throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "Prix absent dans le service pièces"); return v instanceof BigDecimal b ? b : new BigDecimal(v.toString()); }
    private int intValue(Object v) { return v instanceof Number n ? n.intValue() : 0; }
    private List<String> stringList(Object v) { return v instanceof List<?> l ? l.stream().map(String::valueOf).toList() : List.of(); }
}
