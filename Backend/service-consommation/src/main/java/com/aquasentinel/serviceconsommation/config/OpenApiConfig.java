package com.aquasentinel.serviceconsommation.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.LinkedHashMap;
import java.util.Map;

@Configuration
public class OpenApiConfig {

    private static final Map<String, String> ERREURS = Map.of(
            "400", "Bad Request;indexM3 : must be greater than or equal to 0",
            "404", "Not Found;Relevé introuvable : 99",
            "409", "Conflict;Un relevé existe déjà pour le compteur CPT-001 à 2026-12-20T08:00",
            "422", "Unprocessable Entity;Le compteur CPT-001 n'est plus actif (REPLACED)",
            "503", "Service Unavailable;Building Service indisponible. Réessayez plus tard.");

    @Bean
    public OpenAPI openAPI() {
        return new OpenAPI()
                .addServersItem(new Server().url("http://localhost:8090"))
                .info(new Info()
                        .title("AquaSentinel - Service Consommation")
                        .description("Releves des compteurs d'eau, corrections et bilans de consommation")
                        .version("1.0"))
                // bouton Authorize : coller le jeton Keycloak
                .components(new Components().addSecuritySchemes("bearer", new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("bearer"));
    }

    // les erreurs sont au format Problem Details, avec un exemple
    @Bean
    public OpenApiCustomizer exemplesErreurs() {
        return api -> api.getPaths().values().forEach(path -> path.readOperations().forEach(operation ->
                operation.getResponses().forEach((code, response) -> {
                    if (ERREURS.containsKey(code)) {
                        response.setContent(new Content().addMediaType("application/problem+json",
                                new MediaType().example(exemple(code))));
                    }
                })));
    }

    private Map<String, Object> exemple(String code) {
        String[] erreur = ERREURS.get(code).split(";");
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("type", "about:blank");
        body.put("title", erreur[0]);
        body.put("status", Integer.valueOf(code));
        body.put("detail", erreur[1]);
        body.put("instance", "/api/measurements");
        body.put("message", erreur[1]);
        return body;
    }

    @Bean
    public OpenApiCustomizer reponsesSecurite() {
        return api -> api.getPaths().values().forEach(path -> path.readOperationsMap().forEach((method, operation) -> {
            operation.getResponses().addApiResponse("401", new ApiResponse().description("Jeton absent ou invalide"));
            if (method != PathItem.HttpMethod.GET) {
                operation.getResponses().addApiResponse("403",
                        new ApiResponse().description("Role ADMIN ou GESTIONNAIRE requis"));
            }
        }));
    }
}
