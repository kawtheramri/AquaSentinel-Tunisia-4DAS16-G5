package com.aquasentinel.serviceconsommation.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "water_measurement",
        uniqueConstraints = @UniqueConstraint(columnNames = {"meter_ref", "measured_at"}),
        indexes = @Index(columnList = "building_id, measured_at"))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class WaterMeasurement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Schema(example = "12")
    private Long id;

    @NotNull
    @Column(name = "building_id", nullable = false)
    @Schema(example = "1")
    private Long buildingId;              // réf. Building.id

    @NotBlank
    @Column(name = "meter_ref", nullable = false, length = 50)
    @Schema(example = "CPT-001")
    private String meterRef;              // réf. Meter.meterRef

    @NotNull
    @PositiveOrZero
    @Column(name = "index_m3", nullable = false, precision = 12, scale = 3)
    @Schema(example = "125.5")
    private BigDecimal indexM3;

    @Column(name = "consumption_m3", precision = 12, scale = 3)
    @Schema(example = "15.5")
    private BigDecimal consumptionM3;     // calculée : index - index précédent

    @NotNull
    @Column(name = "measured_at", nullable = false)
    @Schema(example = "2026-12-20T08:00:00")
    private LocalDateTime measuredAt;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Schema(example = "MANUAL")
    private MeasureSource source;

    @Enumerated(EnumType.STRING)
    @Schema(example = "VALID")
    private MeasureStatus status;

    @Column(name = "recorded_by")
    @Schema(example = "3")
    private Long recordedBy;              // réf. JWT (utilisateur)

    @Column(name = "created_at")
    @Schema(example = "2026-12-20T08:05:00")
    private LocalDateTime createdAt;

    // composition : un relevé possède ses corrections
    @JsonIgnore
    @Builder.Default
    @OneToMany(mappedBy = "measurement", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<MeasurementCorrection> corrections = new ArrayList<>();
}
