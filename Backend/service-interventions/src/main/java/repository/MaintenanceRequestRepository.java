
package repository;

import entity.MaintenanceRequest;
import entity.enums.MaintenanceStatus;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.time.LocalDateTime;

public interface MaintenanceRequestRepository
        extends JpaRepository<MaintenanceRequest, Long> {

    List<MaintenanceRequest> findByStatus(MaintenanceStatus status);

    List<MaintenanceRequest> findByBuildingId(Long buildingId);

    Optional<MaintenanceRequest> findFirstByLeakDetectionIdAndStatusNotInOrderByIdAsc(
            String leakDetectionId, List<MaintenanceStatus> excludedStatuses);

    boolean existsByBuildingIdAndCreatedAtAfter(Long buildingId, LocalDateTime after);

    Long countByStatus(MaintenanceStatus status);

    List<MaintenanceRequest> findDistinctByStatusAndParts_PartReferenceAndParts_ReservationStatus(
            MaintenanceStatus status, String partReference, entity.enums.ReservationStatus reservationStatus);
}
