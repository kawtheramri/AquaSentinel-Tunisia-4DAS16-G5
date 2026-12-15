package repository;

import entity.TechnicianAssignment;
import entity.enums.MaintenanceStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import entity.MaintenanceRequest;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TechnicianAssignmentRepository extends JpaRepository<TechnicianAssignment, Long> {
    @Query("select count(a) from TechnicianAssignment a where a.technicianId=:techId and a.maintenanceRequest.status in :statuses")
    long countActive(@Param("techId") Long techId, @Param("statuses") Collection<MaintenanceStatus> statuses);
    @Query("select count(a) from TechnicianAssignment a where a.technicianId=:techId and a.maintenanceRequest.status in :statuses and a.maintenanceRequest.scheduledDate=:date")
    long countActiveOnDate(@Param("techId") Long techId, @Param("statuses") Collection<MaintenanceStatus> statuses, @Param("date") LocalDate date);

    @Query("select distinct a.maintenanceRequest from TechnicianAssignment a where a.technicianId=:techId and a.unassignedAt is null and a.maintenanceRequest.status in :statuses")
    List<MaintenanceRequest> findRequestsForTechnician(@Param("techId") Long techId, @Param("statuses") Collection<MaintenanceStatus> statuses);
}
