package com.aquasentinel.serviceconsommation.repository;

import com.aquasentinel.serviceconsommation.entity.ProcessedEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, String> {

    List<ProcessedEvent> findTop20ByOrderByProcessedAtDesc();
}
