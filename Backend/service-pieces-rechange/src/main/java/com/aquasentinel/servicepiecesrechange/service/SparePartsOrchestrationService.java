package com.aquasentinel.servicepiecesrechange.service;

import com.aquasentinel.servicepiecesrechange.dto.*;
import com.aquasentinel.servicepiecesrechange.exception.ConflictException;
import com.aquasentinel.servicepiecesrechange.exception.NotFoundException;
import com.aquasentinel.servicepiecesrechange.integration.BuildingClient;
import com.aquasentinel.servicepiecesrechange.integration.LeakDetectionClient;
import com.aquasentinel.servicepiecesrechange.integration.MaintenanceClient;
import com.aquasentinel.servicepiecesrechange.integration.UserClient;
import com.aquasentinel.servicepiecesrechange.integration.dto.BuildingDto;
import com.aquasentinel.servicepiecesrechange.integration.dto.LeakDetectionDto;
import com.aquasentinel.servicepiecesrechange.integration.dto.MaintenanceRequestDto;
import com.aquasentinel.servicepiecesrechange.integration.dto.UserDto;
import com.aquasentinel.servicepiecesrechange.messaging.MessagingConstants;
import com.aquasentinel.servicepiecesrechange.model.*;
import com.aquasentinel.servicepiecesrechange.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class SparePartsOrchestrationService {

    private final SparePartRepository partRepo;
    private final ReservationRepository reservationRepo;
    private final StockMovementRepository movementRepo;
    private final MaintenanceClient maintenanceClient;
    private final LeakDetectionClient leakDetectionClient;
    private final BuildingClient buildingClient;
    private final UserClient userClient;
    private final SparePartService sparePartService;
    private final Optional<RabbitTemplate> rabbitTemplate;

    @Value("${app.messaging.enabled:false}")
    private boolean messagingEnabled;

    // ---------------- SYNC 1 (1 microservice: maintenance) ----------------
    @Transactional
    public SmartReserveResponse smartReserve(SmartReserveRequest req) {
        MaintenanceRequestDto mr = maintenanceClient.getRequest(req.maintenanceRequestId());
        if (mr.isClosedLike()) {
            throw new ConflictException("Reservation refusee: intervention " + mr.status() + " (id=" + mr.id() + ")");
        }
        if (!mr.isActiveForReservation()) {
            throw new ConflictException("Reservation refusee: statut intervention non reservable: " + mr.status());
        }

        SparePart part = partRepo.findByReferenceIgnoreCase(req.partReference().trim())
                .orElseThrow(() -> new NotFoundException("Piece introuvable: " + req.partReference()));

        Optional<Reservation> existing = reservationRepo.findByMaintenanceRequestIdAndSparePartIdAndStatusIn(
                mr.id(), part.getId(), List.of(ReservationStatus.RESERVED, ReservationStatus.HOLD));
        if (existing.isPresent()) {
            Reservation r = existing.get();
            return toSmartResponse(r, mr, "IDEMPOTENT", "Reservation active deja existante pour cette intervention/piece");
        }

        String priority = mr.priority() == null ? "MEDIUM" : mr.priority().toUpperCase();
        int available = part.getAvailableQuantity();
        int safetyFloor = part.getMinThreshold() == null ? 0 : part.getMinThreshold();
        int remainingAfter = available - req.quantity();

        boolean critical = "CRITICAL".equals(priority) || "HIGH".equals(priority);
        if (req.quantity() > part.getQuantityInStock()) {
            throw new ConflictException("PartOutOfStock: stock physique insuffisant pour " + part.getReference()
                    + " (physique=" + part.getQuantityInStock() + ", demande=" + req.quantity() + ")");
        }
        if (!critical && remainingAfter < 0) {
            throw new ConflictException("PartOutOfStock: stock disponible insuffisant pour " + part.getReference()
                    + " (disponible=" + available + ", demande=" + req.quantity() + ")");
        }
        if (!critical && remainingAfter < safetyFloor) {
            throw new ConflictException("Stock protege: reservation refusee pour priorite " + priority
                    + " car le disponible passerait sous le seuil de securite (" + remainingAfter + " < " + safetyFloor + ")");
        }

        // For critical requests we allow dipping into safety buffer but not below zero available.
        if (critical && remainingAfter < 0) {
            throw new ConflictException("PartOutOfStock: stock disponible insuffisant meme pour priorite " + priority);
        }

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime expiresAt = computeExpiry(now, priority, mr.scheduledDate());

        part.reserve(req.quantity());
        partRepo.save(part);

        Reservation reservation = reservationRepo.save(Reservation.builder()
                .maintenanceRequestId(mr.id())
                .sparePart(part)
                .quantity(req.quantity())
                .status(ReservationStatus.RESERVED)
                .reservedAt(now)
                .expiresAt(expiresAt)
                .source("SMART_RESERVE")
                .note("priority=" + priority)
                .build());

        movementRepo.save(StockMovement.builder()
                .sparePart(part)
                .reservation(reservation)
                .type(MovementType.RESERVE)
                .quantity(req.quantity())
                .movementDate(now)
                .reference("MAINT-" + mr.id() + "/PRIORITY-" + priority)
                .build());

        String decision = (remainingAfter < safetyFloor) ? "RESERVED_WITH_SAFETY_OVERRIDE" : "RESERVED";
        String reason = (remainingAfter < safetyFloor)
                ? "Priorite elevee: reservation autorisee malgre franchissement du seuil de securite"
                : "Reservation creee avec politique de priorite";
        return toSmartResponse(reservation, mr, decision, reason);
    }

    private SmartReserveResponse toSmartResponse(Reservation r, MaintenanceRequestDto mr, String decision, String reason) {
        return new SmartReserveResponse(r.getId(), mr.id(), r.getSparePart().getReference(), r.getQuantity(),
                r.getStatus().name(), mr.status(), mr.priority(), r.getExpiresAt(), decision, reason);
    }

    private LocalDateTime computeExpiry(LocalDateTime now, String priority, LocalDate scheduledDate) {
        int hours = switch (priority == null ? "MEDIUM" : priority.toUpperCase()) {
            case "CRITICAL" -> 4;
            case "HIGH" -> 8;
            case "LOW" -> 48;
            default -> 24;
        };
        LocalDateTime byPriority = now.plusHours(hours);
        if (scheduledDate != null) {
            LocalDateTime bySchedule = scheduledDate.plusDays(1).atStartOfDay();
            // keep the earlier expiry to avoid forgotten reservations
            return byPriority.isBefore(bySchedule) ? byPriority : bySchedule;
        }
        return byPriority;
    }
    // ---------------- SYNC 2 (1 microservice: leak detection) ----------------
    @Transactional
    public RepairKitResponse recommendRepairKit(RepairKitRequest req) {
        LeakDetectionDto leak = leakDetectionClient.getLeak(req.leakDetectionId());
        String risk = leak.riskLevel() == null ? "MEDIUM" : leak.riskLevel().toUpperCase();
        List<KitRule> rules = rulesFor(leak, risk);

        List<RepairKitResponse.RepairKitItem> items = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        int fulfillable = 0;

        for (KitRule rule : rules) {
            List<SparePart> candidates = partRepo.findAll().stream()
                    .filter(p -> p.getCategory() != null && p.getCategory().getName() != null)
                    .filter(p -> p.getCategory().getName().equalsIgnoreCase(rule.category()))
                    .sorted(Comparator
                            .comparingInt(SparePart::getAvailableQuantity).reversed()
                            .thenComparing(p -> p.getUnitPrice() == null ? BigDecimal.ZERO : p.getUnitPrice()))
                    .toList();

            SparePart chosen = candidates.stream().filter(p -> p.getAvailableQuantity() >= rule.quantity()).findFirst().orElse(null);
            SparePart substitute = null;
            if (chosen == null) {
                final SparePart partial = candidates.stream().filter(p -> p.getAvailableQuantity() > 0).findFirst().orElse(null);
                substitute = candidates.stream()
                        .filter(p -> partial == null || !Objects.equals(p.getId(), partial.getId()))
                        .filter(p -> p.getAvailableQuantity() >= rule.quantity())
                        .findFirst().orElse(null);
                chosen = partial;
            }

            if (chosen == null) {
                items.add(new RepairKitResponse.RepairKitItem(rule.category(), null, null, rule.quantity(), 0,
                        false, null, null, null, BigDecimal.ZERO,
                        "Aucune piece disponible dans la categorie " + rule.category()));
                continue;
            }

            int available = chosen.getAvailableQuantity();
            boolean ok = available >= rule.quantity();
            if (ok) fulfillable++;
            BigDecimal lineCost = chosen.getUnitPrice() == null ? BigDecimal.ZERO : chosen.getUnitPrice().multiply(BigDecimal.valueOf(rule.quantity()));
            total = total.add(ok ? lineCost : BigDecimal.ZERO);

            String note = ok ? "Disponible" : "Stock partiel - substitution possible";
            String subRef = (!ok && substitute != null) ? substitute.getReference() : null;
            if (!ok && substitute != null) {
                note = "Stock partiel sur " + chosen.getReference() + ", substitut recommande: " + substitute.getReference();
            }

            items.add(new RepairKitResponse.RepairKitItem(
                    rule.category(),
                    chosen.getReference(),
                    chosen.getName(),
                    rule.quantity(),
                    available,
                    ok,
                    subRef,
                    chosen.getSupplier() != null ? chosen.getSupplier().getName() : null,
                    chosen.getSupplier() != null ? chosen.getSupplier().getLeadTimeDays() : null,
                    lineCost,
                    note
            ));

            // Optional reserve during recommendation (only if explicit)
            if (req.reserve() && ok && req.maintenanceRequestId() != null) {
                try {
                    smartReserve(new SmartReserveRequest(req.maintenanceRequestId(), chosen.getReference(), rule.quantity()));
                } catch (Exception e) {
                    log.warn("Reservation auto kit echouee pour {}: {}", chosen.getReference(), e.getMessage());
                }
            }
        }

        double rate = rules.isEmpty() ? 1.0 : (double) fulfillable / rules.size();
        return new RepairKitResponse(leak.id(), risk, leak.buildingId(), fulfillable == rules.size(), rate, total, items);
    }

    private record KitRule(String category, int quantity) {}

    private List<KitRule> rulesFor(LeakDetectionDto leak, String risk) {
        // Heuristic: choose kit by estimated loss / risk (proxy for leak severity).
        double loss = leak.estimatedLossM3Day() == null ? 0.0 : leak.estimatedLossM3Day();
        List<KitRule> rules = new ArrayList<>();
        if (loss >= 10 || "CRITICAL".equals(risk)) {
            rules.add(new KitRule("Tuyaux", 2));
            rules.add(new KitRule("Vannes", 1));
            rules.add(new KitRule("Joints", 4));
        } else if (loss >= 3 || "HIGH".equals(risk)) {
            rules.add(new KitRule("Vannes", 1));
            rules.add(new KitRule("Joints", 2));
        } else {
            rules.add(new KitRule("Joints", 2));
        }
        // Always include meter check material for medium/high suspicion
        if (!"LOW".equals(risk)) {
            rules.add(new KitRule("Compteurs", 1));
        }
        return rules;
    }
    // ---------------- SYNC 3 (>=2 services: maintenance + building + users) ----------------
    @Transactional
    public ReadinessCheckResponse readinessCheck(Long maintenanceRequestId, ReadinessCheckRequest req) {
        MaintenanceRequestDto mr = maintenanceClient.getRequest(maintenanceRequestId);
        if (mr.isClosedLike()) {
            throw new ConflictException("Intervention non preparable car statut=" + mr.status());
        }

        BuildingDto building = buildingClient.getBuilding(mr.buildingId());
        boolean buildingCritical = building.isCritical();

        boolean technicianAvailable = false;
        if (mr.assignments() != null && !mr.assignments().isEmpty()) {
            // validate at least one assigned technician is ACTIVE/AVAILABLE
            for (MaintenanceRequestDto.AssignmentDto a : mr.assignments()) {
                if (a.technicianId() == null) continue;
                try {
                    UserDto u = userClient.getUser(a.technicianId());
                    if (u.isAvailableTechnician()) { technicianAvailable = true; break; }
                } catch (Exception ignored) {
                    // keep checking others
                }
            }
        } else {
            // no assignment yet: check there is at least one available technician in pool
            technicianAvailable = !userClient.getAvailableTechnicians().isEmpty();
        }

        List<ReadinessCheckResponse.Line> lines = new ArrayList<>();
        List<String> blocking = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        int readyLines = 0;
        int maxLeadDays = 0;

        for (ReadinessCheckRequest.Item item : req.items()) {
            SparePart part = partRepo.findByReferenceIgnoreCase(item.partReference().trim())
                    .orElseThrow(() -> new NotFoundException("Piece introuvable: " + item.partReference()));

            int available = part.getAvailableQuantity();
            boolean canFulfill = available >= item.quantity();
            String status;
            Long reservationId = null;
            boolean reservedNow = false;

            Optional<Reservation> existing = reservationRepo.findByMaintenanceRequestIdAndSparePartIdAndStatusIn(
                    mr.id(), part.getId(), List.of(ReservationStatus.RESERVED, ReservationStatus.HOLD));

            if (existing.isPresent()) {
                status = "ALREADY_RESERVED";
                reservationId = existing.get().getId();
                canFulfill = true;
            } else if (canFulfill && req.reserveIfAvailable()) {
                Reservation r = reserveInternalForReadiness(mr, part, item.quantity(), buildingCritical);
                reservationId = r.getId();
                reservedNow = true;
                status = "RESERVED";
            } else if (canFulfill) {
                status = "AVAILABLE";
            } else {
                status = available > 0 ? "PARTIAL" : "OUT_OF_STOCK";
            }

            if (canFulfill) readyLines++;

            String substitute = null;
            if (!canFulfill) {
                substitute = partRepo.findAll().stream()
                        .filter(p -> !Objects.equals(p.getId(), part.getId()))
                        .filter(p -> p.getCategory() != null && part.getCategory() != null
                                && Objects.equals(p.getCategory().getId(), part.getCategory().getId()))
                        .filter(p -> p.getAvailableQuantity() >= item.quantity())
                        .sorted(Comparator.comparingInt(SparePart::getAvailableQuantity).reversed())
                        .map(SparePart::getReference)
                        .findFirst().orElse(null);
                String reason = "Manque piece " + part.getReference() + " (demande=" + item.quantity() + ", disponible=" + available + ")";
                if (buildingCritical) reason = "[CRITIQUE BATIMENT] " + reason;
                blocking.add(reason);
            }

            Integer lead = part.getSupplier() != null ? part.getSupplier().getLeadTimeDays() : null;
            if (lead != null) maxLeadDays = Math.max(maxLeadDays, lead);
            BigDecimal lineCost = part.getUnitPrice() == null ? BigDecimal.ZERO : part.getUnitPrice().multiply(BigDecimal.valueOf(item.quantity()));
            if (canFulfill) total = total.add(lineCost);

            lines.add(new ReadinessCheckResponse.Line(
                    part.getReference(), part.getName(), item.quantity(), available,
                    reservedNow, reservationId, status, substitute, lead, part.getStorageLocation(), lineCost
            ));
        }

        if (!technicianAvailable) blocking.add("Aucun technicien disponible/valide pour cette intervention");

        int readinessScore = (int) Math.round((lines.isEmpty() ? 1.0 : (double) readyLines / lines.size()) * 100);
        if (!technicianAvailable) readinessScore = Math.min(readinessScore, 60);
        boolean ready = blocking.isEmpty() && readinessScore == 100;

        LocalDateTime dispatchAt = LocalDateTime.now().plusHours(ready ? 2 : Math.max(24, maxLeadDays * 24L));

        // Escalate blocking reason for critical building shortages
        if (buildingCritical && lines.stream().anyMatch(l -> !"AVAILABLE".equals(l.status()) && !"RESERVED".equals(l.status()) && !"ALREADY_RESERVED".equals(l.status()))) {
            blocking.add(0, "BLOCKING_CRITICAL_SHORTAGE: batiment critique avec pieces manquantes");
        }

        return new ReadinessCheckResponse(mr.id(), building.id(), building.name(), buildingCritical,
                mr.status(), mr.priority(), technicianAvailable, ready, readinessScore, total, dispatchAt, lines, blocking);
    }

    private Reservation reserveInternalForReadiness(MaintenanceRequestDto mr, SparePart part, int qty, boolean buildingCritical) {
        if (part.getAvailableQuantity() < qty) {
            throw new ConflictException("Stock insuffisant pour " + part.getReference());
        }
        LocalDateTime now = LocalDateTime.now();
        String priority = mr.priority() == null ? "MEDIUM" : mr.priority();
        part.reserve(qty);
        partRepo.save(part);
        Reservation reservation = reservationRepo.save(Reservation.builder()
                .maintenanceRequestId(mr.id())
                .sparePart(part)
                .quantity(qty)
                .status(ReservationStatus.RESERVED)
                .reservedAt(now)
                .expiresAt(computeExpiry(now, priority, mr.scheduledDate()))
                .source("READINESS_CHECK")
                .note(buildingCritical ? "critical-building" : "standard")
                .build());
        movementRepo.save(StockMovement.builder()
                .sparePart(part).reservation(reservation).type(MovementType.RESERVE).quantity(qty)
                .movementDate(now).reference("MAINT-" + mr.id() + "/READINESS").build());
        return reservation;
    }
    // ---------------- SYNC 4 (>=2 services: interventions + leak detection + building) ----------------
    // Own transaction: HTTP failures must not mark a caller's transaction rollback-only.
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW)
    public RestockPlanResponse generateRestockPlan(RestockPlanRequest req) {
        int horizonDays = req.horizonOrDefault();
        List<MaintenanceRequestDto> interventions = maintenanceClient.getAll().stream()
                .filter(m -> m.status() != null && Set.of("OPEN", "ASSIGNED", "IN_PROGRESS", "WAITING_PART").contains(m.status().toUpperCase()))
                .toList();
        List<LeakDetectionDto> leaks = leakDetectionClient.getActiveLeaks().stream()
                .filter(l -> l.status() == null || !Set.of("RESOLVED", "FALSE_POSITIVE").contains(l.status().toUpperCase()))
                .toList();

        long criticalLeaks = leaks.stream().filter(l -> {
            String r = l.riskLevel() == null ? "" : l.riskLevel().toUpperCase();
            return "HIGH".equals(r) || "CRITICAL".equals(r);
        }).count();

        // demand from active interventions (simple heuristic by priority)
        Map<Long, Integer> projectedDemand = new HashMap<>(); // partId -> qty
        Map<Long, String> reasons = new HashMap<>();
        for (MaintenanceRequestDto m : interventions) {
            // reserve pressure proxy: critical interventions likely consume 1 valve/joint/pipe set
            int factor = "CRITICAL".equalsIgnoreCase(m.priority()) ? 2 : ("HIGH".equalsIgnoreCase(m.priority()) ? 1 : 1);
            for (SparePart p : partRepo.findAll()) {
                int baseNeed = 0;
                String cat = p.getCategory() != null ? p.getCategory().getName() : "";
                if ("Joints".equalsIgnoreCase(cat)) baseNeed = factor;
                else if (("Vannes".equalsIgnoreCase(cat) || "Tuyaux".equalsIgnoreCase(cat)) && ("CRITICAL".equalsIgnoreCase(m.priority()) || "HIGH".equalsIgnoreCase(m.priority()))) baseNeed = 1;
                if (baseNeed > 0) {
                    projectedDemand.merge(p.getId(), baseNeed, Integer::sum);
                    reasons.merge(p.getId(), "interventions actives", (a,b) -> a);
                }
            }
        }

        // demand from leaks (risk-based anticipation)
        for (LeakDetectionDto leak : leaks) {
            String risk = leak.riskLevel() == null ? "MEDIUM" : leak.riskLevel().toUpperCase();
            boolean severe = "CRITICAL".equals(risk) || "HIGH".equals(risk) || (leak.estimatedLossM3Day() != null && leak.estimatedLossM3Day() >= 5);
            if (!severe) continue;

            // building criticality weighting
            boolean criticalBuilding = false;
            if (leak.buildingId() != null) {
                try { criticalBuilding = buildingClient.getBuilding(leak.buildingId()).isCritical(); }
                catch (Exception e) { log.debug("Building lookup failed for restock plan: {}", e.getMessage()); }
            }
            int bonus = criticalBuilding ? 1 : 0;

            for (SparePart p : partRepo.findAll()) {
                String cat = p.getCategory() != null ? p.getCategory().getName() : "";
                int need = 0;
                if ("Joints".equalsIgnoreCase(cat)) need = 2 + bonus;
                if ("Vannes".equalsIgnoreCase(cat)) need = 1;
                if ("Tuyaux".equalsIgnoreCase(cat) && "CRITICAL".equals(risk)) need = 1 + bonus;
                if (need > 0) {
                    projectedDemand.merge(p.getId(), need, Integer::sum);
                    reasons.merge(p.getId(), "fuites actives " + risk + (criticalBuilding ? "+batiment critique" : ""), (a,b) -> a.contains("fuites") ? a : a + " + fuites actives");
                }
            }
        }

        List<RestockPlanResponse.Item> items = new ArrayList<>();
        BigDecimal totalCost = BigDecimal.ZERO;
        LocalDate today = LocalDate.now();

        for (SparePart p : partRepo.findAll()) {
            int demand = projectedDemand.getOrDefault(p.getId(), 0);
            // add reserved pressure as baseline demand
            demand += p.getReservedQuantity();
            int available = p.getAvailableQuantity();
            int deficit = Math.max(0, demand - available);
            int safetyTarget = Math.max(p.getMinThreshold() == null ? 0 : p.getMinThreshold(), demand);
            int target = p.getMaxCapacity() != null ? Math.max(safetyTarget, Math.min(p.getMaxCapacity(), safetyTarget + 2)) : safetyTarget;
            int reorderQty = Math.max(0, target - p.getQuantityInStock());
            if (reorderQty == 0 && deficit == 0 && available > (p.getMinThreshold() == null ? 0 : p.getMinThreshold())) continue;

            Integer lead = p.getSupplier() != null ? p.getSupplier().getLeadTimeDays() : null;
            int leadDays = lead == null ? 7 : lead;
            String priority;
            if (deficit > 0 && leadDays >= horizonDays) priority = "URGENT";
            else if (deficit > 0) priority = "TO_ORDER";
            else if (available <= (p.getMinThreshold() == null ? 0 : p.getMinThreshold())) priority = "TO_ORDER";
            else priority = "WATCH";

            LocalDate orderBy = today.plusDays(Math.max(0, horizonDays - leadDays));
            BigDecimal estCost = (p.getUnitPrice() == null ? BigDecimal.ZERO : p.getUnitPrice()).multiply(BigDecimal.valueOf(reorderQty));
            totalCost = totalCost.add(estCost);

            items.add(new RestockPlanResponse.Item(
                    p.getId(), p.getReference(), p.getName(),
                    p.getSupplier() != null ? p.getSupplier().getName() : null,
                    lead, p.getQuantityInStock(), p.getReservedQuantity(), available,
                    demand, deficit, reorderQty, estCost, priority, orderBy,
                    reasons.getOrDefault(p.getId(), "surveillance seuil")
            ));
        }

        items.sort(Comparator.comparing((RestockPlanResponse.Item i) -> switch (i.priority()) { case "URGENT" -> 0; case "TO_ORDER" -> 1; default -> 2; })
                .thenComparing(RestockPlanResponse.Item::projectedDeficit, Comparator.reverseOrder()));

        return new RestockPlanResponse(horizonDays, interventions.size(), (int) criticalLeaks, totalCost, items);
    }
    // ---------------- ASYNC support methods ----------------
    @Transactional
    public void handleLeakDetected(com.aquasentinel.servicepiecesrechange.messaging.LeakDetectedEvent event) {
        if (event == null || event.leakId() == null) return;
        String risk = event.riskLevel() == null ? "MEDIUM" : event.riskLevel().toUpperCase();
        if (!Set.of("HIGH", "CRITICAL").contains(risk)) {
            log.info("Leak {} ignoree (risk={})", event.leakId(), risk);
            return;
        }

        RepairKitResponse kit = recommendRepairKitForEvent(event);
        for (RepairKitResponse.RepairKitItem item : kit.items()) {
            if (item.recommendedPartReference() == null) continue;
            SparePart part = partRepo.findByReferenceIgnoreCase(item.recommendedPartReference()).orElse(null);
            if (part == null) continue;

            boolean exists = reservationRepo.findFirstBySourceEventIdAndSparePartIdAndStatusIn(event.leakId(), part.getId(),
                    List.of(ReservationStatus.HOLD, ReservationStatus.RESERVED, ReservationStatus.CONSUMED)).isPresent();
            if (exists) continue;

            int qty = Math.min(item.recommendedQuantity(), Math.max(0, part.getAvailableQuantity()));
            if (qty <= 0) {
                publish(MessagingConstants.RK_STOCK_RISK, Map.of(
                        "type", "STOCK_RISK",
                        "leakId", event.leakId(),
                        "riskLevel", risk,
                        "partReference", part.getReference(),
                        "missingQty", item.recommendedQuantity(),
                        "availableQty", part.getAvailableQuantity(),
                        "reason", "Aucun stock disponible pour fuite critique"
                ));
                continue;
            }

            LocalDateTime now = LocalDateTime.now();
            part.reserve(qty);
            partRepo.save(part);
            Reservation hold = reservationRepo.save(Reservation.builder()
                    .maintenanceRequestId(null)
                    .sparePart(part)
                    .quantity(qty)
                    .status(ReservationStatus.HOLD)
                    .reservedAt(now)
                    .expiresAt(now.plusHours("CRITICAL".equals(risk) ? 2 : 6))
                    .source("LEAK_HOLD")
                    .sourceEventId(event.leakId())
                    .note("auto-hold from leak " + event.leakId() + " risk=" + risk)
                    .build());
            movementRepo.save(StockMovement.builder()
                    .sparePart(part).reservation(hold).type(MovementType.RESERVE).quantity(qty)
                    .movementDate(now).reference("LEAK-" + event.leakId()).build());

            if (qty < item.recommendedQuantity()) {
                publish(MessagingConstants.RK_STOCK_RISK, Map.of(
                        "type", "STOCK_RISK",
                        "leakId", event.leakId(),
                        "riskLevel", risk,
                        "partReference", part.getReference(),
                        "missingQty", item.recommendedQuantity() - qty,
                        "availableQty", part.getAvailableQuantity(),
                        "reason", "Stock partiel reserve en HOLD"
                ));
            }
        }
    }

    private RepairKitResponse recommendRepairKitForEvent(com.aquasentinel.servicepiecesrechange.messaging.LeakDetectedEvent event) {
        LeakDetectionDto leak = new LeakDetectionDto(event.leakId(), event.buildingId(), null, null, null,
                event.detectedAt(), null, null, null, null, event.estimatedLossM3Day(), event.riskLevel(), "NEW");
        // reuse rule logic without remote call
        String risk = leak.riskLevel() == null ? "MEDIUM" : leak.riskLevel().toUpperCase();
        List<KitRule> rules = rulesFor(leak, risk);
        List<RepairKitResponse.RepairKitItem> items = new ArrayList<>();
        for (KitRule rule : rules) {
            List<SparePart> candidates = partRepo.findAll().stream()
                    .filter(p -> p.getCategory() != null && p.getCategory().getName() != null)
                    .filter(p -> p.getCategory().getName().equalsIgnoreCase(rule.category()))
                    .sorted(Comparator.comparingInt(SparePart::getAvailableQuantity).reversed())
                    .toList();
            SparePart chosen = candidates.stream().filter(p -> p.getAvailableQuantity() > 0).findFirst().orElse(null);
            if (chosen == null) {
                items.add(new RepairKitResponse.RepairKitItem(rule.category(), null, null, rule.quantity(), 0, false, null, null, null, BigDecimal.ZERO, "Rupture"));
            } else {
                items.add(new RepairKitResponse.RepairKitItem(rule.category(), chosen.getReference(), chosen.getName(),
                        rule.quantity(), chosen.getAvailableQuantity(), chosen.getAvailableQuantity() >= rule.quantity(),
                        null, chosen.getSupplier() != null ? chosen.getSupplier().getName() : null,
                        chosen.getSupplier() != null ? chosen.getSupplier().getLeadTimeDays() : null,
                        chosen.getUnitPrice() == null ? BigDecimal.ZERO : chosen.getUnitPrice().multiply(BigDecimal.valueOf(rule.quantity())),
                        "auto"));
            }
        }
        return new RepairKitResponse(leak.id(), risk, leak.buildingId(), false, 0, BigDecimal.ZERO, items);
    }

    @Transactional
    public Map<String, Object> handleMaintenanceStatusChanged(com.aquasentinel.servicepiecesrechange.messaging.MaintenanceStatusChangedEvent event) {
        if (event == null || event.maintenanceRequestId() == null) return Map.of("ignored", true);
        String newStatus = event.newStatus() == null ? "" : event.newStatus().toUpperCase();
        List<Reservation> reservations = reservationRepo.findByMaintenanceRequestIdAndStatusIn(event.maintenanceRequestId(),
                List.of(ReservationStatus.HOLD, ReservationStatus.RESERVED));

        int confirmed = 0; int released = 0; int extended = 0;
        for (Reservation r : reservations) {
            if ("COMPLETED".equals(newStatus)) {
                // confirm by default unless explicit partsUsed says otherwise; if partsUsed provided, only confirm listed ones
                boolean shouldConsume = event.partsUsed() == null || event.partsUsed().isEmpty()
                        || event.partsUsed().stream().anyMatch(p -> p.partReference() != null
                        && p.partReference().equalsIgnoreCase(r.getSparePart().getReference()));
                if (shouldConsume) { confirmReservationInternal(r, "MAINT-" + event.maintenanceRequestId() + "/COMPLETED"); confirmed++; }
                else { releaseReservationInternal(r, "RELEASE_UNUSED_ON_COMPLETION"); released++; }
            } else if ("CANCELLED".equals(newStatus)) {
                releaseReservationInternal(r, "MAINT_CANCELLED"); released++;
            } else if ("IN_PROGRESS".equals(newStatus)) {
                r.setExpiresAt(LocalDateTime.now().plusHours(8));
                r.setNote((r.getNote() == null ? "" : r.getNote() + " | ") + "ttl-extended-in-progress");
                reservationRepo.save(r);
                extended++;
            }
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", "RESERVATIONS_RECONCILED");
        payload.put("maintenanceRequestId", event.maintenanceRequestId());
        payload.put("newStatus", newStatus);
        payload.put("confirmed", confirmed);
        payload.put("released", released);
        payload.put("extended", extended);
        payload.put("timestamp", LocalDateTime.now().toString());
        publish(MessagingConstants.RK_RESERVATIONS_RECONCILED, payload);
        return payload;
    }

    @Transactional
    public void confirmReservationInternal(Reservation reservation, String reference) {
        if (reservation.getStatus() == ReservationStatus.CONSUMED) return;
        SparePart part = reservation.getSparePart();
        part.confirmUsage(reservation.getQuantity());
        partRepo.save(part);
        reservation.setStatus(ReservationStatus.CONSUMED);
        reservation.setConfirmedAt(LocalDateTime.now());
        reservationRepo.save(reservation);
        movementRepo.save(StockMovement.builder().sparePart(part).reservation(reservation).type(MovementType.EXIT)
                .quantity(reservation.getQuantity()).movementDate(LocalDateTime.now()).reference(reference).build());
    }

    @Transactional
    public void releaseReservationInternal(Reservation reservation, String reason) {
        if (reservation.getStatus() == ReservationStatus.RELEASED || reservation.getStatus() == ReservationStatus.EXPIRED) return;
        if (reservation.getStatus() == ReservationStatus.CONSUMED) return;
        SparePart part = reservation.getSparePart();
        part.release(reservation.getQuantity());
        part.refreshStatus();
        partRepo.save(part);
        reservation.setStatus("TTL_EXPIRED".equals(reason) ? ReservationStatus.EXPIRED : ReservationStatus.RELEASED);
        reservation.setNote((reservation.getNote() == null ? "" : reservation.getNote() + " | ") + reason);
        reservationRepo.save(reservation);
        movementRepo.save(StockMovement.builder().sparePart(part).reservation(reservation).type(MovementType.RELEASE)
                .quantity(reservation.getQuantity()).movementDate(LocalDateTime.now()).reference(reason).build());
    }

    public void publish(String routingKey, Object payload) {
        if (!messagingEnabled || rabbitTemplate.isEmpty()) {
            log.info("[EVENT:{}] {}", routingKey, payload);
            return;
        }
        try {
            rabbitTemplate.get().convertAndSend(MessagingConstants.EXCHANGE, routingKey, payload);
        } catch (Exception e) {
            log.warn("Publication RabbitMQ echouee ({}): {}", routingKey, e.getMessage());
        }
    }
}


