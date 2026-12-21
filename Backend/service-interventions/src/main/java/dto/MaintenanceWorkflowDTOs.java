package dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class MaintenanceWorkflowDTOs {
    private MaintenanceWorkflowDTOs() {}
    public record EstimateRequest(List<@Valid Part> parts, @Min(0) Double estimatedHours) {
        public record Part(@NotBlank String partReference, @NotNull @Min(1) Integer quantity) {}
    }
    public record Warning(String code, String message, String partReference, List<String> substitutions) {}
    public record EstimateResponse(BigDecimal laborCost, BigDecimal partsCost, BigDecimal urgencySurcharge,
                                   BigDecimal total, LocalDate earliestStartDate, boolean slaBreached,
                                   List<Warning> warnings) {}
}
