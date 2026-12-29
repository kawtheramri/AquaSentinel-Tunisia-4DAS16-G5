package com.aquasentinel.servicedetectionfuites.controller;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Technique", description = "Vérification de la répartition de charge")
@ApiResponse(responseCode = "401", description = "Jeton JWT absent, expiré ou invalide", content = @Content)
@RestController
public class PingController {

    @Value("${server.port}")
    private String port;

    @Operation(summary = "Savoir quelle instance répond (load balancing)")
    @ApiResponse(responseCode = "200", description = "Port de l'instance")
    @GetMapping("/api/leaks/ping")
    public String ping() {
        return "reponse de l'instance " + port;
    }
}