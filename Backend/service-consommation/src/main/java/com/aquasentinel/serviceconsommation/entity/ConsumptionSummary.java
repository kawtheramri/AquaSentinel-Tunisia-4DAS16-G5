package com.aquasentinel.serviceconsommation.entity;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "consumption_summary",
        uniqueConstraints = @UniqueConstraint(columnNames = {"building_id", "period_type", "period_start"}))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ConsumptionSummary {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Schema(example = "2")
    private Long id;

    @Column(name = "building_id", nullable = false)
    @Schema(example = "1")
    private Long buildingId;              // réf. Building.id

    @Enumerated(EnumType.STRING)
    @Column(name = "period_type", nullable = false)
    @Schema(example = "MONTH")
    private PeriodType periodType;

    @Column(name = "period_start", nullable = false)
    @Schema(example = "2026-12-01")
    private LocalDate periodStart;

    @Column(name = "period_end", nullable = false)
    @Schema(example = "2026-12-31")
    private LocalDate periodEnd;

    @Column(name = "total_m3", precision = 14, scale = 3)
    @Schema(example = "42.5")
    private BigDecimal totalM3;

    @Column(name = "measurement_count")
    @Schema(example = "6")
    private Integer measurementCount;

    @Column(name = "variation_pct", precision = 6, scale = 2)
    @Schema(example = "8.5")
    private BigDecimal variationPct;      // par rapport à la période précédente

    @Column(name = "computed_at")
    @Schema(example = "2026-12-31T23:00:00")
    private LocalDateTime computedAt;
}
