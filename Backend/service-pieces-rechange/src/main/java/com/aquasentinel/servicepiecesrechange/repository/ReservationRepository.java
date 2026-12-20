package com.aquasentinel.servicepiecesrechange.repository;

import com.aquasentinel.servicepiecesrechange.model.Reservation;
import com.aquasentinel.servicepiecesrechange.model.ReservationStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {

    List<Reservation> findBySparePartIdOrderByReservedAtDesc(Long sparePartId);

    List<Reservation> findByMaintenanceRequestIdOrderByReservedAtDesc(Long maintenanceRequestId);

    List<Reservation> findByStatusOrderByReservedAtDesc(ReservationStatus status);

    List<Reservation> findByMaintenanceRequestIdAndStatusOrderByReservedAtDesc(Long maintenanceRequestId, ReservationStatus status);

    Optional<Reservation> findByMaintenanceRequestIdAndSparePartId(Long maintenanceRequestId, Long sparePartId);

    Optional<Reservation> findByMaintenanceRequestIdAndSparePartIdAndStatusIn(Long maintenanceRequestId, Long sparePartId, List<ReservationStatus> statuses);

    Optional<Reservation> findFirstBySourceEventIdAndSparePartIdAndStatusIn(String sourceEventId, Long sparePartId, List<ReservationStatus> statuses);

    List<Reservation> findByStatusInAndExpiresAtBefore(List<ReservationStatus> statuses, LocalDateTime now);

    List<Reservation> findByMaintenanceRequestIdAndStatusIn(Long maintenanceRequestId, List<ReservationStatus> statuses);
}
