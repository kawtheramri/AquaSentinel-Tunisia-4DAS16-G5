package com.aquasentinel.servicedetectionfuites.repository;

import com.aquasentinel.servicedetectionfuites.model.BuildingFlowProfile;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface BuildingFlowProfileRepository extends MongoRepository<BuildingFlowProfile, Long> {
}
