package com.aquasentinel.servicedetectionfuites.controller;

import com.aquasentinel.servicedetectionfuites.model.DetectionStatus;
import com.aquasentinel.servicedetectionfuites.model.LeakDetection;
import com.aquasentinel.servicedetectionfuites.repository.LeakDetectionRepository;
import com.aquasentinel.servicedetectionfuites.service.LeakConfirmationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/leaks")
@RequiredArgsConstructor
public class LeakConfirmController {

    private final LeakDetectionRepository leakRepo;
    private final LeakConfirmationService confirmationService;

    @PostMapping("/{id}/confirm")
    public ResponseEntity<Object> confirm(@PathVariable String id) {
        Optional<LeakDetection> found = leakRepo.findById(id);
        if (found.isEmpty()) return ResponseEntity.notFound().build();
        LeakDetection l = found.get();
        if (l.getStatus() == DetectionStatus.RESOLVED || l.getStatus() == DetectionStatus.FALSE_POSITIVE) {
            return ResponseEntity.status(409).body(Map.of("error", "Fuite déjà clôturée : " + l.getStatus()));
        }
        l = confirmationService.confirm(l, "VERIFICATION_MANUELLE");
        return ResponseEntity.accepted().body(Map.<String, Object>of(
                "leakId", l.getId(),
                "status", l.getStatus(),
                "riskLevel", l.getRiskLevel(),
                "event", "leak.confirmed publié vers Maintenance"));
    }
}
