package repository;

import entity.PartUsage;
import entity.enums.ReservationStatus;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PartUsageRepository extends JpaRepository<PartUsage, Long> {
    boolean existsByMaintenanceRequestIdAndReservationStatus(Long requestId, ReservationStatus status);
}
