package com.aquasentinel.servicedetectionfuites.repository;

import com.aquasentinel.servicedetectionfuites.model.RepairWatch;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

public interface RepairWatchRepository extends MongoRepository<RepairWatch, String> {
    Optional<RepairWatch> findFirstByBuildingIdAndStatus(Long buildingId, String status);
}
