package com.aquasentinel.serviceconsommation.repository;

import com.aquasentinel.serviceconsommation.entity.ProcessedEvent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, String> {
}
