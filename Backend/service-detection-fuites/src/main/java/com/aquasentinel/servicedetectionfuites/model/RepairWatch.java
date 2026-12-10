package com.aquasentinel.servicedetectionfuites.model;

import lombok.*;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

@Document(collection = "repair_watches")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RepairWatch {

    public static final String ACTIVE = "ACTIVE";
    public static final String VALIDATED = "VALIDEE";
    public static final String FAILED = "ECHEC";

    @Id
    private String id;
    @Indexed
    private Long buildingId;
    private String leakId;
    private Long interventionId;
    private LocalDateTime startedAt;
    private double baselineDailyM3;
    private int normalReadings;
    private int abnormalReadings;
    private String status;
    private LocalDateTime closedAt;
}
