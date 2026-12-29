package com.aquasentinel.servicedetectionfuites.controller;

import com.aquasentinel.servicedetectionfuites.model.DetectionStatus;
import com.aquasentinel.servicedetectionfuites.model.LeakDetection;
import com.aquasentinel.servicedetectionfuites.repository.LeakDetectionRepository;
import com.aquasentinel.servicedetectionfuites.service.LeakConfirmationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.Optional;

@Tag(name = "Fuites", description = "Détection, vérification et confirmation des fuites")
@ApiResponse(responseCode = "401", description = "Jeton JWT absent, expiré ou invalide", content = @Content)
@RestController
@RequestMapping("/api/leaks")
@RequiredArgsConstructor
public class LeakConfirmController {

    private final LeakDetectionRepository leakRepo;
    private final LeakConfirmationService confirmationService;

    @Operation(summary = "Confirmer une fuite",
            description = "Passe la fuite de NEW à VERIFIED, puis publie leak.confirmed (Facturation) et leak.alert.confirmed (Interventions) dans RabbitMQ (traitement asynchrone).")
    @ApiResponse(responseCode = "202", description = "Confirmation acceptée, événement publié",
            content = @Content(mediaType = "application/json", examples = @ExampleObject(value =
                    "{\"leakId\": \"6b33cd40f45af14c8bb5580e\", \"status\": \"VERIFIED\", \"riskLevel\": \"HIGH\", \"event\": \"leak.confirmed publié vers Maintenance\"}")))
    @ApiResponse(responseCode = "404", description = "Fuite introuvable (réponse sans corps)", content = @Content)
    @ApiResponse(responseCode = "409", description = "Fuite déjà clôturée (RESOLVED ou FALSE_POSITIVE)",
            content = @Content(mediaType = "application/json", examples = @ExampleObject(value =
                    "{\"error\": \"Fuite déjà clôturée : RESOLVED\"}")))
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
