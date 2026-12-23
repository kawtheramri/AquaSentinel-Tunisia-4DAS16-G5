package com.aquasentinel.serviceconsommation.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

// pour verifier le load balancing via la Gateway
@RestController
public class PingController {

    @Value("${server.port}")
    private String port;

    @GetMapping("/api/measurements/ping")
    public String ping() {
        return "reponse de l'instance " + port;
    }
}
