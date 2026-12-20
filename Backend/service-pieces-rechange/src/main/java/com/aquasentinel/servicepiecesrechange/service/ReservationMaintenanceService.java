package com.aquasentinel.servicepiecesrechange.service;

import com.aquasentinel.servicepiecesrechange.dto.RestockPlanRequest;
import com.aquasentinel.servicepiecesrechange.dto.RestockPlanResponse;
import com.aquasentinel.servicepiecesrechange.messaging.MessagingConstants;
import com.aquasentinel.servicepiecesrechange.model.Reservation;
import com.aquasentinel.servicepiecesrechange.model.ReservationStatus;
import com.aquasentinel.servicepiecesrechange.repository.ReservationRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.*;

@Service
@Slf4j
public class ReservationMaintenanceService {

    private final ReservationRepository reservationRepository;
    private final SparePartsOrchestrationService orchestrationService;
    private final TransactionTemplate transactionTemplate;

    public ReservationMaintenanceService(ReservationRepository reservationRepository,
                                         SparePartsOrchestrationService orchestrationService,
                                         PlatformTransactionManager transactionManager) {
        this.reservationRepository = reservationRepository;
        this.orchestrationService = orchestrationService;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    // ASYNC 3: expiration scan + restock signal publication.
    // DB updates commit before the remote restock call so an HTTP failure cannot
    // mark the reservation transaction rollback-only.
    @Scheduled(
            fixedDelayString = "${spare-parts.reservation.expire-interval-ms:60000}",
            initialDelayString = "${spare-parts.reservation.initial-delay-ms:30000}"
    )
    public void expireAndSignalRestock() {
        Integer expiredCount = transactionTemplate.execute(status -> releaseExpiredReservations());
        if (expiredCount != null && expiredCount > 0) {
            log.info("Reservations expirees/liberees: {}", expiredCount);
        }
        signalRestock();
    }

    private int releaseExpiredReservations() {
        LocalDateTime now = LocalDateTime.now();
        List<Reservation> expired = reservationRepository.findByStatusInAndExpiresAtBefore(
                List.of(ReservationStatus.HOLD, ReservationStatus.RESERVED), now);

        int expiredCount = 0;
        for (Reservation r : expired) {
            orchestrationService.releaseReservationInternal(r, "TTL_EXPIRED");
            expiredCount++;

            // HashMap accepte null (Map.of plantait pour les HOLD sans maintenanceRequestId)
            Map<String, Object> event = new HashMap<>();
            event.put("type", "RESERVATION_EXPIRED");
            event.put("reservationId", r.getId());
            event.put("partReference", r.getSparePart().getReference());
            event.put("maintenanceRequestId", r.getMaintenanceRequestId());
            event.put("quantity", r.getQuantity());
            event.put("expiredAt", now.toString());
            event.put("source", r.getSource());
            orchestrationService.publish(MessagingConstants.RK_RESERVATION_EXPIRED, event);
        }
        return expiredCount;
    }

    private void signalRestock() {
        try {
            RestockPlanResponse plan = orchestrationService.generateRestockPlan(new RestockPlanRequest(14));
            plan.items().stream()
                    .filter(i -> "URGENT".equals(i.priority()) || "TO_ORDER".equals(i.priority()))
                    .limit(20)
                    .forEach(i -> {
                        Map<String, Object> restock = new HashMap<>();
                        restock.put("type", "RESTOCK_NEEDED");
                        restock.put("partReference", i.reference());
                        restock.put("supplierName", i.supplierName());
                        restock.put("priority", i.priority());
                        restock.put("suggestedOrderQty", i.suggestedOrderQty());
                        restock.put("projectedDeficit", i.projectedDeficit());
                        restock.put("orderByDate", String.valueOf(i.orderByDate()));
                        restock.put("reason", i.reason());
                        orchestrationService.publish(MessagingConstants.RK_RESTOCK_NEEDED, restock);
                    });
        } catch (Exception e) {
            // Don't fail scheduler on integration hiccups
            log.warn("Generation plan de reappro (scheduler) ignoree: {}", e.getMessage());
        }
    }
}