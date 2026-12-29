package com.aquasentinel.serviceconsommation.repository;

import com.aquasentinel.serviceconsommation.entity.LeakLoss;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LeakLossRepository extends JpaRepository<LeakLoss, String> {

    List<LeakLoss> findByBuildingId(Long buildingId);

    List<LeakLoss> findTop20ByOrderByResolvedAtDesc();
}
