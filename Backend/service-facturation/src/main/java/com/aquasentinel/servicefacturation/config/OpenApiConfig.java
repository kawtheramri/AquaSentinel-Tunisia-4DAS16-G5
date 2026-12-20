package com.aquasentinel.servicefacturation.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI billingOpenApi() {
        return new OpenAPI()
                .addServersItem(new Server().url("http://localhost:8090"))
                .info(new Info()
                        .title("AquaSentinel Tunisia — Billing Service API")
                        .description("API REST de gestion des factures d'eau, des plans tarifaires et des estimations d'économies.")
                        .version("1.0.0"));
    }
}
