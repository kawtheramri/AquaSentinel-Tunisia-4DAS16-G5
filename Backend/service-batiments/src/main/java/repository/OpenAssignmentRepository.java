package repository;

import entity.ManagerAssignment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

// affectations encore ouvertes d'un gestionnaire (utilise quand le compte est desactive)
public interface OpenAssignmentRepository extends JpaRepository<ManagerAssignment, Long> {
    List<ManagerAssignment> findByManagerIdAndUnassignedAtIsNull(Long managerId);
}
