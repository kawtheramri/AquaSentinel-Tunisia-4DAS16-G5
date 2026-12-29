package com.aquasentinel.servicedetectionfuites.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

@Schema(description = "Fuite détectée dans un bâtiment")
@Document(collection = "leak_detections")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LeakDetection {

    @Schema(description = "Identifiant (créé par le service)", example = "6b33cd40f45af14c8bb5580e", accessMode = Schema.AccessMode.READ_ONLY)
    @Id
    private String id;

    @Schema(description = "Identifiant du bâtiment", example = "1")
    @Indexed
    private Long buildingId;              // réf. Building.id
    @Schema(description = "Identifiant du relevé, unique : un relevé donne une seule fuite. Facultatif : s'il manque, le service génère MANUEL- suivi d'un UUID", example = "REL-2026-001")
    @Indexed(unique = true)
    private String measurementId;         // réf. WaterMeasurement.id (1 relevé = 1 analyse)
    @Schema(description = "Identifiant de l'intervention liée", example = "12")
    private Long maintenanceRequestId;    // réf. Maintenance.id
    @Schema(description = "Règle active associée (choisie par le service)", example = "6b33c8811a13caea87c68718", accessMode = Schema.AccessMode.READ_ONLY)
    @Indexed
    private String ruleId;                // ASSOCIATION → DetectionRule (* → 1)

    @Schema(description = "Date de détection", example = "2026-12-29T16:09:52", accessMode = Schema.AccessMode.READ_ONLY)
    private LocalDateTime detectedAt;
    @Schema(description = "Fuite simulée pour un test", example = "false")
    @JsonProperty("isSimulated")
    private boolean isSimulated;
    @Schema(description = "Méthode de détection", example = "NIGHT_FLOW", requiredMode = Schema.RequiredMode.REQUIRED)
    private DetectionMethod method;
    @Schema(description = "Consommation mesurée (m³/jour)", example = "18.5", requiredMode = Schema.RequiredMode.REQUIRED)
    private Double measuredValue;
    @Schema(description = "Consommation attendue (m³/jour)", example = "12.0", requiredMode = Schema.RequiredMode.REQUIRED)
    private Double expectedValue;
    @Schema(description = "Perte estimée (m³/jour) : mesurée moins attendue", example = "6.5", accessMode = Schema.AccessMode.READ_ONLY)
    private Double estimatedLossM3Day;
    @Schema(description = "Risque selon l'écart : LOW, MEDIUM (25 %), HIGH (50 %), CRITICAL (100 %)", example = "HIGH", accessMode = Schema.AccessMode.READ_ONLY)
    private RiskLevel riskLevel;
    @Schema(description = "Statut de la fuite", example = "NEW", accessMode = Schema.AccessMode.READ_ONLY)
    private DetectionStatus status;

    /** Calcule la perte estimée et le niveau de risque. */
    public void analyze() {
        this.estimatedLossM3Day = Math.max(0, measuredValue - expectedValue);
        double pct = expectedValue <= 0 ? 100 : (measuredValue - expectedValue) / expectedValue * 100;
        if (pct >= 100)      this.riskLevel = RiskLevel.CRITICAL;
        else if (pct >= 50)  this.riskLevel = RiskLevel.HIGH;
        else if (pct >= 25)  this.riskLevel = RiskLevel.MEDIUM;
        else                 this.riskLevel = RiskLevel.LOW;
        this.status = DetectionStatus.NEW;
    }

    public void verify()            { this.status = DetectionStatus.VERIFIED; }
    public void markFalsePositive() { this.status = DetectionStatus.FALSE_POSITIVE; }
    public void resolve()           { this.status = DetectionStatus.RESOLVED; }
}
