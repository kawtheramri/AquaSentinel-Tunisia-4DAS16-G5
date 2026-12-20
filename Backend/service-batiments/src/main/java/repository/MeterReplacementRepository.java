package repository;

import entity.MeterReplacement;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MeterReplacementRepository extends JpaRepository<MeterReplacement, Long> {
    List<MeterReplacement> findByBuildingIdOrderByReplacedAtDesc(Long buildingId);
    void deleteByBuildingId(Long buildingId);
}
