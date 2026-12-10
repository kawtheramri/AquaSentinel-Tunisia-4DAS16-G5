package com.aquasentinel.servicepiecesrechange.controller;

import com.aquasentinel.servicepiecesrechange.messaging.LeakDetectedEvent;
import com.aquasentinel.servicepiecesrechange.messaging.MaintenanceStatusChangedEvent;
import com.aquasentinel.servicepiecesrechange.service.ReservationMaintenanceService;
import com.aquasentinel.servicepiecesrechange.service.SparePartsOrchestrationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/parts/orchestration/events")
@RequiredArgsConstructor
@Tag(name = "Spare Parts Events (dev)", description = "Simulation des evenements asynchrones pour demo sans RabbitMQ")
public class SparePartsEventSimulationController {

    private final SparePartsOrchestrationService orchestrationService;
    private final ReservationMaintenanceService reservationMaintenanceService;

    @Operation(summary = "A1 - Simuler event leak.detected")
    @PostMapping("/leak-detected")
    public Map<String, Object> simulateLeakDetected(@RequestBody LeakDetectedEvent event) {
        orchestrationService.handleLeakDetected(event);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("status", "processed");
        res.put("type", "leak.detected");
        res.put("leakId", event == null ? null : event.leakId());
        res.put("riskLevel", event == null ? null : event.riskLevel());
        return res;
    }

    @Operation(summary = "A2 - Simuler event maintenance.status.changed")
    @PostMapping("/maintenance-status-changed")
    public Map<String, Object> simulateMaintenanceStatusChanged(@RequestBody MaintenanceStatusChangedEvent event) {
        return orchestrationService.handleMaintenanceStatusChanged(event);
    }

    @Operation(summary = "A3 - Declencher scan expiration + publication restock")
    @PostMapping("/run-expiry-scan")
    public Map<String, Object> runExpiryScan() {
        reservationMaintenanceService.expireAndSignalRestock();
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("status", "processed");
        res.put("type", "reservation.expiry.scan");
        return res;
    }
}
