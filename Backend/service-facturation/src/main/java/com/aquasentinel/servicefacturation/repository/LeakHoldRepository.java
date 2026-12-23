package com.aquasentinel.servicefacturation.repository;

import com.aquasentinel.servicefacturation.entity.LeakHold;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface LeakHoldRepository extends JpaRepository<LeakHold, Long> {
    Optional<LeakHold> findByLeakId(String leakId);
    boolean existsByBuildingIdAndResolvedAtIsNull(Long buildingId);
}
