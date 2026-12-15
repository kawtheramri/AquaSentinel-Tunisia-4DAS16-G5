package dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;

public record CompleteInterventionDTO(@NotNull Result result,
        @NotNull @PositiveOrZero Double actualDurationHours, String notes,
        @DecimalMin("0.0") BigDecimal laborCost) {
    public enum Result { SUCCESS, FAILED }
}
