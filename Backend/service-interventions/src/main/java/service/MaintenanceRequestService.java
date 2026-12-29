package service;

import dto.*;
import entity.MaintenanceRequest;
import entity.StatusHistory;
import entity.enums.MaintenanceStatus;
import entity.enums.Priority;
import entity.enums.ReservationStatus;
import entity.TechnicianAssignment;
import entity.PartUsage;
import dto.AssignmentDTOs;
import dto.ReservePartsDTO;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.beans.factory.annotation.Qualifier;
import java.util.Comparator;
import java.util.Map;
import java.util.Objects;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.ArrayList;
import java.util.Arrays;
import repository.TechnicianAssignmentRepository;
import repository.PartUsageRepository;
import repository.StatusHistoryRepository;
import exception.ResourceNotFoundException;
import exception.BusinessException;
import repository.MaintenanceRequestRepository;
import service.InterventionMetrics;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class MaintenanceRequestService {

    private final MaintenanceRequestRepository repository;
    private final TechnicianAssignmentRepository assignmentRepository;
    private final PartUsageRepository partUsageRepository;
    private final StatusHistoryRepository historyRepository;
    private final RestClient.Builder restClientBuilder;
    private final InterventionMetrics metrics;

    private static final List<MaintenanceStatus> ACTIVE = List.of(MaintenanceStatus.ASSIGNED, MaintenanceStatus.IN_PROGRESS);

    @Transactional(noRollbackFor = BusinessException.class)
    public AssignmentDTOs.AssignmentResult assign(Long id) {
        return assign(id, null);
    }

    @Transactional(noRollbackFor = BusinessException.class)
    public AssignmentDTOs.AssignmentResult assign(Long id, Long excludedTechnicianId) {
        MaintenanceRequest request = findOrThrow(id);
        if (request.getStatus() != MaintenanceStatus.OPEN)
            throw new BusinessException(HttpStatus.CONFLICT, "Seules les demandes OPEN peuvent être affectées");
        List<AssignmentDTOs.Technician> technicians;
        try {
            AssignmentDTOs.TechnicianPage body = restClientBuilder.build().get()
                    .uri("http://service-utilisateurs/api/users?role=TECHNICIAN&status=ACTIVE&active=true")
                    .retrieve().body(AssignmentDTOs.TechnicianPage.class);
            technicians = body == null || body.content() == null ? List.of() : body.content();
        } catch (RestClientException ex) { throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "Service utilisateurs indisponible"); }
        AssignmentDTOs.Technician selected = technicians.stream()
                .filter(Objects::nonNull).filter(t -> t.id() != null)
                .filter(t -> !Objects.equals(t.id(), excludedTechnicianId))
                .filter(t -> t.status() == null || "ACTIVE".equalsIgnoreCase(t.status()))
                .filter(t -> request.getPriority() != Priority.CRITICAL || "CONFIRME".equalsIgnoreCase(t.level()))
                .filter(t -> assignmentRepository.countActive(t.id(), ACTIVE) < 3)
                .filter(t -> request.getScheduledDate() == null || assignmentRepository.countActiveOnDate(t.id(), ACTIVE, request.getScheduledDate()) < 2)
                .min(Comparator.comparingLong((AssignmentDTOs.Technician t) -> assignmentRepository.countActive(t.id(), ACTIVE))
                        .thenComparing((AssignmentDTOs.Technician t) -> specialityMatches(t.speciality(), request) ? 0 : 1))
                .orElse(null);
        if (selected == null) {
            request.setToReassign(true);
            repository.save(request);
            throw new BusinessException(HttpStatus.CONFLICT, "Aucun technicien disponible");
        }
        MaintenanceStatus old = request.getStatus();
        TechnicianAssignment assignment = new TechnicianAssignment();
        assignment.setTechnicianId(selected.id()); assignment.setTechnicianName(selected.fullName());
        assignment.setAssignedAt(LocalDateTime.now()); assignment.setMaintenanceRequest(request);
        request.getAssignments().add(assignment);
        request.setStatus(MaintenanceStatus.ASSIGNED); request.setToReassign(false);
        appendHistory(request, old, MaintenanceStatus.ASSIGNED);
        repository.save(request);
        return new AssignmentDTOs.AssignmentResult(id, selected.id(), selected.fullName(), request.getStatus().name());
    }

    @Transactional(noRollbackFor = BusinessException.class)
    public ReservePartsDTO.ReservationResult reserveParts(Long id, ReservePartsDTO dto) {
        MaintenanceRequest request = findOrThrow(id);
        if (request.getStatus() != MaintenanceStatus.OPEN && request.getStatus() != MaintenanceStatus.ASSIGNED && request.getStatus() != MaintenanceStatus.WAITING_PART)
            throw new BusinessException(HttpStatus.CONFLICT, "Statut invalide pour réserver des pièces");
        if (partUsageRepository.existsByMaintenanceRequestIdAndReservationStatus(id, ReservationStatus.RESERVED))
            throw new BusinessException(HttpStatus.CONFLICT, "Des pièces sont déjà réservées");
        List<Map<String,Object>> missing = new ArrayList<>();
        List<Map<String,Object>> parts = new ArrayList<>();
        try {
            for (ReservePartsDTO.Item item : dto.parts()) {
                @SuppressWarnings("unchecked") Map<String,Object> part = restClientBuilder.build().get()
                        .uri("http://service-pieces-rechange/api/parts/reference/{reference}", item.partReference())
                        .retrieve().body(Map.class);
                parts.add(part);
                if (part == null) { missing.add(Map.of("partReference", item.partReference(), "availableStock", 0)); continue; }
                int available = number(part.getOrDefault("availableQuantity", part.getOrDefault("quantityInStock", 0)));
                if (available < item.quantity()) missing.add(Map.of("partReference", item.partReference(), "availableStock", available,
                        "substitutions", part.getOrDefault("substitutions", List.of())));
            }
        } catch (RestClientException ex) { throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "Service pièces indisponible"); }
        if (!missing.isEmpty()) {
            request.getParts().removeIf(p -> p.getReservationStatus() == ReservationStatus.PENDING);
            for (int i=0;i<dto.parts().size();i++) {
                ReservePartsDTO.Item item=dto.parts().get(i); PartUsage pending=new PartUsage();
                pending.setPartReference(item.partReference()); pending.setQuantity(item.quantity());
                Map<String,Object> details=parts.get(i);
                if (details != null && details.get("unitPrice") != null) pending.setUnitPrice(new BigDecimal(details.get("unitPrice").toString()));
                pending.setReservationStatus(ReservationStatus.PENDING); pending.setMaintenanceRequest(request); request.getParts().add(pending);
            }
            MaintenanceStatus old=request.getStatus(); request.setStatus(MaintenanceStatus.WAITING_PART);
            StatusHistory stockHistory=appendHistory(request, old, MaintenanceStatus.WAITING_PART);
            stockHistory.setDescription("Pièces en attente de réapprovisionnement"); repository.save(request);
            throw new BusinessException(HttpStatus.CONFLICT, "Stock insuffisant", missing);
        }
        List<Long> reservationIds = new ArrayList<>(); List<PartUsage> usages = new ArrayList<>();
        try {
            for (int i=0;i<dto.parts().size();i++) {
                ReservePartsDTO.Item item=dto.parts().get(i);
                @SuppressWarnings("unchecked") Map<String,Object> reservation = restClientBuilder.build().post()
                        .uri("http://service-pieces-rechange/api/parts/reserve")
                        .body(Map.of("partReference", item.partReference(), "quantity", item.quantity(), "maintenanceRequestId", id))
                        .retrieve().body(Map.class);
                if (reservation == null || reservation.get("id") == null) throw new IllegalStateException("Réponse de réservation invalide");
                Long reservationId=Long.valueOf(reservation.get("id").toString()); reservationIds.add(reservationId);
                PartUsage usage=new PartUsage(); usage.setPartReference(item.partReference()); usage.setQuantity(item.quantity());
                Object price=parts.get(i).get("unitPrice"); usage.setUnitPrice(price instanceof BigDecimal b ? b : new BigDecimal(price.toString()));
                usage.setReservationId(reservationId); usage.setReservationStatus(ReservationStatus.RESERVED); usage.setMaintenanceRequest(request);
                usages.add(usage);
            }
        } catch (RuntimeException ex) {
            for (Long reservationId : reservationIds) try { restClientBuilder.build().patch().uri("http://service-pieces-rechange/api/reservations/{reservationId}/release", reservationId).retrieve().toBodilessEntity(); }
            catch (RestClientException compensation) { ex.addSuppressed(compensation); }
            if (ex instanceof RestClientException) throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "Service pièces indisponible; réservations compensées si possible");
            throw new BusinessException(HttpStatus.CONFLICT, "Réservation impossible; réservations compensées si possible");
        }
        request.getParts().removeIf(p -> p.getReservationStatus() == ReservationStatus.PENDING);
        request.getParts().addAll(usages);
        BigDecimal total=usages.stream().map(p -> p.getUnitPrice().multiply(BigDecimal.valueOf(p.getQuantity()))).reduce(BigDecimal.ZERO, BigDecimal::add);
        request.setPartsCost(total);
        MaintenanceStatus old=request.getStatus();
        if (old == MaintenanceStatus.WAITING_PART) {
            boolean hasActiveAssignment=request.getAssignments().stream().anyMatch(a -> a.getUnassignedAt()==null);
            request.setStatus(hasActiveAssignment ? MaintenanceStatus.ASSIGNED : MaintenanceStatus.OPEN);
        }
        if (old != request.getStatus()) appendHistory(request, old, request.getStatus());
        repository.save(request);
        return new ReservePartsDTO.ReservationResult(id, request.getStatus().name(), total);
    }

    private boolean specialityMatches(String speciality, MaintenanceRequest request) {
        return speciality != null && request.getLeakDetectionId() != null && speciality.toLowerCase().contains("fuite");
    }
    private int number(Object value) { return value instanceof Number n ? n.intValue() : Integer.parseInt(value.toString()); }
    private StatusHistory appendHistory(MaintenanceRequest request, MaintenanceStatus oldStatus, MaintenanceStatus newStatus) {
        StatusHistory history=new StatusHistory(); history.setOldStatus(oldStatus); history.setNewStatus(newStatus);
        history.setChangedAt(LocalDateTime.now()); history.setMaintenanceRequest(request); request.getHistory().add(history); return history;
    }

    public MaintenanceRequestResponseDTO create(MaintenanceRequestCreateDTO dto) {
        MaintenanceRequest m = new MaintenanceRequest();
        applyFields(m, dto);
        m.setStatus(MaintenanceStatus.OPEN);

        // Première ligne d'historique (association StatusHistory 1..*)
        StatusHistory h = new StatusHistory();
        h.setOldStatus(null);
        h.setNewStatus(MaintenanceStatus.OPEN);
        h.setChangedAt(LocalDateTime.now());
        h.setMaintenanceRequest(m);
        m.getHistory().add(h);

        MaintenanceRequest saved = repository.save(m);
        metrics.interventionCreated(dto.priority());
        return toDto(saved);
    }    @Transactional(readOnly = true)
    public List<MaintenanceRequestResponseDTO> getAll() {
        return repository.findAll().stream().map(this::toDto).toList();
    }

    @Transactional(readOnly = true)
    public MaintenanceRequestResponseDTO getById(Long id) {
        return toDto(findOrThrow(id));
    }

    public MaintenanceRequestResponseDTO update(Long id, MaintenanceRequestCreateDTO dto) {
        MaintenanceRequest m = findOrThrow(id);
        applyFields(m, dto);
        return toDto(repository.save(m));
    }

    public void delete(Long id) {
        // les entités filles sont supprimées en cascade
        repository.delete(findOrThrow(id));
    }

    // ---------- méthodes privées ----------

    private MaintenanceRequest findOrThrow(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("MaintenanceRequest " + id + " introuvable"));
    }

    private void applyFields(MaintenanceRequest m, MaintenanceRequestCreateDTO dto) {
        m.setBuildingId(dto.buildingId());
        m.setLeakDetectionId(dto.leakDetectionId());
        m.setPriority(dto.priority());
        m.setScheduledDate(dto.scheduledDate());
        m.setEstimatedLossM3Day(dto.estimatedLossM3Day());
    }

    private MaintenanceRequestResponseDTO toDto(MaintenanceRequest m) {
        return new MaintenanceRequestResponseDTO(
                m.getId(),
                m.getBuildingId(),
                m.getLeakDetectionId(),
                m.getPriority(),
                m.getStatus(),
                m.getScheduledDate(),
                m.getCompletedAt(),
                m.getEstimatedLossM3Day(),
                m.getLaborCost(),
                m.getPartsCost(),
                m.getAssignments().stream()
                        .map(a -> new AssignmentResponseDTO(
                                a.getId(), a.getTechnicianId(),
                                a.getAssignedAt(), a.getUnassignedAt(), a.getReason()))
                        .toList(),
                m.getHistory().stream()
                        .map(h -> new StatusHistoryResponseDTO(
                                h.getId(), h.getOldStatus(), h.getNewStatus(), h.getChangedAt(), h.getDescription()))
                        .toList()
        );
    }
}
