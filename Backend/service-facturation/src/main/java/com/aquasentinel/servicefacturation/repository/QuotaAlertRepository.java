package com.aquasentinel.servicefacturation.repository;

import com.aquasentinel.servicefacturation.entity.QuotaAlert;
import com.aquasentinel.servicefacturation.enums.AlertLevel;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface QuotaAlertRepository extends JpaRepository<QuotaAlert, Long> {
    boolean existsByBuildingIdAndBillingMonthAndLevel(Long buildingId, String billingMonth, AlertLevel level);
    List<QuotaAlert> findByBuildingIdOrderByCreatedAtDesc(Long buildingId);
}
