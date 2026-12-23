package com.aquasentinel.serviceconsommation.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

// A3 : volume perdu par une fuite reparee (evenement leak.resolved)
@Entity
@Table(name = "leak_loss", indexes = @Index(columnList = "building_id"))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LeakLoss {

    @Id
    @Column(name = "leak_id", length = 50)
    private String leakId;                // réf. LeakDetection.id

    @Column(name = "building_id", nullable = false)
    private Long buildingId;

    @Column(name = "loss_m3_day")
    private double lossM3Day;

    @Column(name = "started_at", nullable = false)
    private LocalDateTime startedAt;

    @Column(name = "resolved_at", nullable = false)
    private LocalDateTime resolvedAt;
}
