package com.aquasentinel.servicefacturation.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.servers.Server;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;
import java.util.Map;

/** Documentation OpenAPI : toutes les requêtes passent par la Gateway (jeton Keycloak requis). */
@Configuration
public class OpenApiConfig {

    private static final Map<String, String> SUMMARIES = Map.ofEntries(
            Map.entry("GET /api/invoices", "Lister les factures (filtres : bâtiment, statut)"),
            Map.entry("POST /api/invoices", "Créer une facture"),
            Map.entry("GET /api/invoices/{id}", "Consulter une facture"),
            Map.entry("PUT /api/invoices/{id}", "Modifier une facture"),
            Map.entry("DELETE /api/invoices/{id}", "Supprimer une facture"),
            Map.entry("PATCH /api/invoices/{id}/status", "Changer le statut (bloqué si une fuite est en cours)"),
            Map.entry("GET /api/tariff-plans", "Lister les plans tarifaires"),
            Map.entry("POST /api/tariff-plans", "Créer un plan tarifaire et ses tranches"),
            Map.entry("GET /api/tariff-plans/{id}", "Consulter un plan tarifaire"),
            Map.entry("PUT /api/tariff-plans/{id}", "Modifier un plan tarifaire"),
            Map.entry("DELETE /api/tariff-plans/{id}", "Supprimer un plan tarifaire"),
            Map.entry("GET /api/billing/projection/{buildingId}", "Projeter la facture de fin de mois (Consommation)"),
            Map.entry("GET /api/billing/tariff-proposal/{buildingId}", "Proposer un plan et un quota (Bâtiments)"),
            Map.entry("POST /api/billing/invoices/generate", "Générer une facture (Bâtiments + Consommation)"),
            Map.entry("POST /api/billing/invoices/{invoiceId}/leak-adjustment",
                    "Dégrever après réparation (Interventions + Consommation)"),
            Map.entry("GET /api/billing/quota-alerts", "Lister les alertes de quota"),
            Map.entry("GET /api/billing/buildings/{buildingId}/verify", "Vérifier un bâtiment"),
            Map.entry("GET /api/billing/consumption/{buildingId}", "Résumer la consommation d'une période"));

    @Bean
    public OpenAPI billingOpenApi(@Value("${gateway.public.url:http://localhost:8090}") String gatewayUrl) {
        return new OpenAPI()
                .servers(List.of(new Server().url(gatewayUrl).description("API Gateway")))
                .info(new Info()
                        .title("AquaSentinel Tunisia — Billing Service API")
                        .description("Factures d'eau, plans tarifaires, dégrèvements et alertes de quota. "
                                + "Rôles autorisés : ADMIN, AGENT_FACTURATION.")
                        .version("1.0.0"));
    }

    /** Ajoute les résumés et les codes d'erreur à chaque opération. */
    @Bean
    public OpenApiCustomizer billingDocumentation() {
        return openApi -> openApi.getPaths().forEach((path, item) ->
                item.readOperationsMap().forEach((method, operation) -> {
                    String summary = SUMMARIES.get(method.name() + " " + path);
                    if (summary != null) {
                        operation.setSummary(summary);
                    }
                    add(operation.getResponses(), "401", "Jeton absent ou invalide");
                    add(operation.getResponses(), "403", "Rôle non autorisé");
                    if (path.contains("{")) {
                        add(operation.getResponses(), "404", "Ressource introuvable");
                    }
                    if (!"GET".equals(method.name())) {
                        add(operation.getResponses(), "400", "Données invalides ou règle métier non respectée");
                        add(operation.getResponses(), "409", "Doublon ou élément encore référencé");
                    }
                    if (path.startsWith("/api/billing")) {
                        add(operation.getResponses(), "503", "Service distant indisponible");
                    }
                }));
    }

    private void add(Map<String, ApiResponse> responses, String code, String description) {
        responses.putIfAbsent(code, new ApiResponse().description(description));
    }
}
