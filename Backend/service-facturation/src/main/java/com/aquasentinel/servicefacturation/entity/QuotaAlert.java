package com.aquasentinel.servicefacturation.entity;

import com.aquasentinel.servicefacturation.enums.AlertLevel;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/** Une seule alerte par bâtiment, mois et niveau. */
@Entity
@Table(name = "quota_alert",
        uniqueConstraints = @UniqueConstraint(columnNames = {"building_id", "billing_month", "alert_level"}))
@Getter
@Setter
public class QuotaAlert {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "building_id", nullable = false)
    private Long buildingId;

    @Column(name = "billing_month", nullable = false, length = 7)
    private String billingMonth;

    @Enumerated(EnumType.STRING)
    @Column(name = "alert_level", nullable = false, length = 20)
    private AlertLevel level;

    private Double consumedM3;
    private Double quotaM3;
    private Double projectedM3;
    private LocalDateTime createdAt = LocalDateTime.now();
}
