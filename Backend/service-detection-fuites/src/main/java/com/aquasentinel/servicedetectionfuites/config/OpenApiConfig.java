package com.aquasentinel.servicedetectionfuites.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI leakDetectionOpenApi() {
        return new OpenAPI()
                .addServersItem(new Server().url("http://localhost:8090"))
                .info(new Info()
                        .title("AquaSentinel Tunisia — Leak Detection Service API")
                        .description("API REST de détection des fuites, des règles de détection et des vérifications.")
                        .version("1.0.0"));
    }
}
