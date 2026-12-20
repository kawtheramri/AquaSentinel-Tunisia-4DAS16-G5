package com.aquasentinel.servicebatiments.dispatch;

import com.aquasentinel.servicebatiments.dispatch.dto.EmergencyDispatchPlanResponse;
import com.aquasentinel.servicebatiments.dispatch.dto.EmergencyDispatchRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/buildings")
@Tag(name = "Emergency Dispatch Orchestration", description = "Synchronous cross-service emergency readiness and dispatch planning")
public class EmergencyDispatchController {

    private final EmergencyDispatchService emergencyDispatchService;

    public EmergencyDispatchController(EmergencyDispatchService emergencyDispatchService) {
        this.emergencyDispatchService = emergencyDispatchService;
    }

    @PostMapping("/{buildingId}/emergency-dispatch-plan")
    @Operation(summary = "Generate an emergency dispatch and impact assessment plan for a building")
    public ResponseEntity<EmergencyDispatchPlanResponse> generateEmergencyDispatchPlanRest(
            @PathVariable Long buildingId,
            @RequestBody(required = false) EmergencyDispatchRequest request) {
        return ResponseEntity.ok(emergencyDispatchService.buildEmergencyDispatchPlan(buildingId, request));
    }

    @MutationMapping
    public EmergencyDispatchPlanResponse generateEmergencyDispatchPlan(
            @Argument Long buildingId,
            @Argument String incidentType,
            @Argument String targetZone,
            @Argument List<String> requiredPartReferences) {
        EmergencyDispatchRequest request = new EmergencyDispatchRequest();
        request.setIncidentType(incidentType);
        request.setTargetZone(targetZone);
        request.setRequiredPartReferences(requiredPartReferences);
        return emergencyDispatchService.buildEmergencyDispatchPlan(buildingId, request);
    }
}