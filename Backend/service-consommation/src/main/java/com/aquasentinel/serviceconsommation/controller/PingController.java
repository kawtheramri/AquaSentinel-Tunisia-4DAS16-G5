package com.aquasentinel.serviceconsommation.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

// pour verifier le load balancing via la Gateway
@Tag(name = "Test")
@RestController
public class PingController {

    @Value("${server.port}")
    private String port;

    @Operation(summary = "Port de l'instance qui repond (load balancing)")
    @ApiResponse(responseCode = "200", description = "Port de l'instance")
    @GetMapping("/api/measurements/ping")
    public String ping() {
        return "reponse de l'instance " + port;
    }
}
