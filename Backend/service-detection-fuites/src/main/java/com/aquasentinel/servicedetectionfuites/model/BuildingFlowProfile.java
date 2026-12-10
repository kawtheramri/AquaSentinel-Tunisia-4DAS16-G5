package com.aquasentinel.servicedetectionfuites.model;

import lombok.*;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

@Document(collection = "building_flow_profiles")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BuildingFlowProfile {

    @Id
    private Long buildingId;
    private double avgDailyM3;          // consommation normale apprise (m³/jour)
    private int samples;                // nombre de relevés normaux appris
    private int consecutiveAnomalies;   // relevés anormaux d'affilée
    private LocalDateTime lastMeasuredAt;
}
