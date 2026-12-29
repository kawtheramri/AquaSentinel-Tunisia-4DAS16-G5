package com.example.userservice.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Documentation OpenAPI du User Service, affichée dans le Swagger unifié de la Gateway
 * (/swagger-ui.html -> "User Service", récupérée via /docs/utilisateurs/v3/api-docs).
 */
@Configuration
public class OpenApiConfig {

    private static final String BEARER = "bearerAuth";

    @Bean
    public OpenAPI userServiceOpenApi() {
        return new OpenAPI()
                // "/" = même origine que la page Swagger : la Gateway, quel que soit son port (8080, 8090…)
                .addServersItem(new Server().url("/").description("Via l'API Gateway (point d'entrée unique)"))
                .components(new Components().addSecuritySchemes(BEARER, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")
                        .description("Jeton Keycloak (realm aquasentinel). Les routes /api/users/** exigent le rôle ADMIN à la Gateway.")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER))
                .info(new Info()
                        .title("AquaSentinel Tunisia — User Service API")
                        .description("""
                                Comptes, rôles et profils techniciens.

                                - **Synchrone** (OpenFeign + Eureka) : S1 à S4 appellent Maintenance, Leak Detection et Building.
                                - **Asynchrone** (RabbitMQ, exchange `aquasentinel.events`) : publie `user.deactivated` et
                                  `user.technician.unavailable`, consomme `intervention.ready / reassigned / completed`.
                                - **Erreurs** : corps JSON commun (timestamp, status, error, message, path).
                                """)
                        .version("2.0.0")
                        .contact(new Contact().name("Manar Fares — équipe 4DAS16 G5").email("manar.fares@esprit.tn")));
    }

    /** Ajoute à chaque route les réponses de sécurité communes (jeton absent ou rôle insuffisant). */
    @Bean
    public OpenApiCustomizer securityResponsesCustomizer() {
        return openApi -> {
            if (openApi.getPaths() == null) return;
            openApi.getPaths().values().forEach(path -> path.readOperations().forEach(operation -> {
                ApiResponses responses = operation.getResponses();
                if (responses == null) {
                    responses = new ApiResponses();
                    operation.setResponses(responses);
                }
                responses.putIfAbsent("401", new ApiResponse().description("Jeton absent, expiré ou invalide"));
                responses.putIfAbsent("403", new ApiResponse().description("Rôle insuffisant (ADMIN requis) ou appel direct sans passer par la Gateway"));
                responses.putIfAbsent("500", new ApiResponse().description("Erreur interne"));
            }));
        };
    }
}
