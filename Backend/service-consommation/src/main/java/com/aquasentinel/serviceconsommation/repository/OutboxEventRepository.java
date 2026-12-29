package com.aquasentinel.serviceconsommation.repository;

import com.aquasentinel.serviceconsommation.entity.OutboxEvent;
import com.aquasentinel.serviceconsommation.entity.OutboxStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, Long> {

    List<OutboxEvent> findTop20ByStatusOrderByIdAsc(OutboxStatus status);

    List<OutboxEvent> findTop20ByOrderByIdDesc();
}
