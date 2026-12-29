package com.aquasentinel.servicedetectionfuites.model;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalTime;

@Schema(description = "Règle de détection de fuite")
@Document(collection = "detection_rules")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DetectionRule {

    @Schema(description = "Identifiant (créé par le service)", example = "6b33c8811a13caea87c68718", accessMode = Schema.AccessMode.READ_ONLY)
    @Id
    private String id;
    @Schema(description = "Méthode de détection", example = "NIGHT_FLOW")
    private DetectionMethod method;
    @Schema(description = "Type de bâtiment concerné, ou ALL pour tous", example = "ALL")
    private String buildingType;
    @Schema(description = "Écart maximal accepté (%)", example = "30.0")
    private Double thresholdPct;
    @Schema(description = "Début de la nuit (règle NIGHT_FLOW)", example = "00:00:00", type = "string")
    private LocalTime nightStart;
    @Schema(description = "Fin de la nuit (règle NIGHT_FLOW)", example = "05:00:00", type = "string")
    private LocalTime nightEnd;
    @Schema(description = "Durée minimale de l'anomalie (heures)", example = "2")
    private Integer minDurationHours;
    @Schema(description = "Règle utilisée ou non", example = "true")
    private boolean active;

    /** La consommation mesurée dépasse-t-elle le seuil de cette règle ? */
    public boolean matches(double measured, double expected) {
        if (expected <= 0) return measured > 0;
        double deviationPct = (measured - expected) / expected * 100;
        return deviationPct >= thresholdPct;
    }

    /** Augmente le seuil de 10 % après une fausse alerte. */
    public void adjustThreshold() {
        this.thresholdPct = this.thresholdPct * 1.10;
    }
}
