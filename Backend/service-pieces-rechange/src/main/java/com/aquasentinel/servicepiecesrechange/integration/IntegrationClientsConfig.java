package com.aquasentinel.servicepiecesrechange.integration;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ExchangeFilterFunction;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;

import java.net.URI;
import java.time.Duration;

@Configuration
public class IntegrationClientsConfig {

    private static final String DEFAULT_MAINTENANCE_URL = "http://service-interventions";
    private static final String DEFAULT_LEAK_URL = "http://service-detection-fuites";
    private static final String DEFAULT_BUILDING_URL = "http://service-batiments";
    private static final String DEFAULT_USERS_URL = "http://service-utilisateurs";

    @Bean
    public ReactorClientHttpConnector sparePartsHttpConnector(
            @Value("${integration.timeout-ms:2500}") String timeoutMs) {
        long ms = 2500L;
        try {
            if (timeoutMs != null && !timeoutMs.isBlank()) {
                ms = Long.parseLong(timeoutMs.trim());
            }
        } catch (NumberFormatException ignored) {
            ms = 2500L;
        }
        HttpClient httpClient = HttpClient.create().responseTimeout(Duration.ofMillis(ms));
        return new ReactorClientHttpConnector(httpClient);
    }

    private WebClient build(WebClient.Builder builder,
                            String baseUrl,
                            String defaultBaseUrl,
                            ReactorClientHttpConnector connector,
                            String gatewaySecret) {
        String effectiveBaseUrl = (baseUrl == null || baseUrl.isBlank()) ? defaultBaseUrl : baseUrl.trim();
        URI parsed = URI.create(effectiveBaseUrl);
        if (parsed.getScheme() == null || parsed.getHost() == null || parsed.getHost().isBlank()) {
            throw new IllegalStateException("Invalid load-balanced WebClient baseUrl: " + effectiveBaseUrl);
        }
        return builder.clone()
                .baseUrl(effectiveBaseUrl)
                .clientConnector(connector)
                .defaultHeader("X-Gateway-Secret", gatewaySecret)
                .filter(jwtRelayFilter())
                .build();
    }

    /** Propage le jeton JWT utilisateur (y compris depuis un listener Rabbit) vers les WebClient. */
    private ExchangeFilterFunction jwtRelayFilter() {
        return (request, next) -> {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication instanceof JwtAuthenticationToken jwtAuth) {
                String token = jwtAuth.getToken().getTokenValue();
                return next.exchange(ClientRequest.from(request)
                        .headers(headers -> headers.setBearerAuth(token))
                        .build());
            }
            return next.exchange(request);
        };
    }

    @Bean
    @Qualifier("maintenanceWebClient")
    public WebClient maintenanceWebClient(WebClient.Builder builder,
                                          @Value("${integration.maintenance.base-url:" + DEFAULT_MAINTENANCE_URL + "}") String baseUrl,
                                          @Value("${gateway.security.secret:aquasentinel-gateway-2026}") String gatewaySecret,
                                          ReactorClientHttpConnector connector) {
        return build(builder, baseUrl, DEFAULT_MAINTENANCE_URL, connector, gatewaySecret);
    }

    @Bean
    @Qualifier("leakWebClient")
    public WebClient leakWebClient(WebClient.Builder builder,
                                   @Value("${integration.leak.base-url:" + DEFAULT_LEAK_URL + "}") String baseUrl,
                                   @Value("${gateway.security.secret:aquasentinel-gateway-2026}") String gatewaySecret,
                                   ReactorClientHttpConnector connector) {
        return build(builder, baseUrl, DEFAULT_LEAK_URL, connector, gatewaySecret);
    }

    @Bean
    @Qualifier("buildingWebClient")
    public WebClient buildingWebClient(WebClient.Builder builder,
                                       @Value("${integration.building.base-url:" + DEFAULT_BUILDING_URL + "}") String baseUrl,
                                       @Value("${gateway.security.secret:aquasentinel-gateway-2026}") String gatewaySecret,
                                       ReactorClientHttpConnector connector) {
        return build(builder, baseUrl, DEFAULT_BUILDING_URL, connector, gatewaySecret);
    }

    @Bean
    @Qualifier("usersWebClient")
    public WebClient usersWebClient(WebClient.Builder builder,
                                    @Value("${integration.users.base-url:" + DEFAULT_USERS_URL + "}") String baseUrl,
                                    @Value("${gateway.security.secret:aquasentinel-gateway-2026}") String gatewaySecret,
                                    ReactorClientHttpConnector connector) {
        return build(builder, baseUrl, DEFAULT_USERS_URL, connector, gatewaySecret);
    }
}
