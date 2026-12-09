package com.aquasentinel.serviceinterventions.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI interventionsOpenApi() {
        return new OpenAPI()
                .addServersItem(new Server().url("http://localhost:8090"))
                .info(new Info()
                        .title("AquaSentinel Tunisia — Maintenance Service API")
                        .description("API REST de gestion des demandes de maintenance, des affectations et des pièces utilisées.")
                        .version("1.0.0"));
    }
}
