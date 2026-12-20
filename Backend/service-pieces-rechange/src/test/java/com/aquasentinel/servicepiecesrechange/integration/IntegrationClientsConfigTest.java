package com.aquasentinel.servicepiecesrechange.integration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.client.DefaultServiceInstance;
import org.springframework.cloud.client.discovery.ReactiveDiscoveryClient;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "eureka.client.register-with-eureka=false",
        "eureka.client.fetch-registry=false"
})
class IntegrationClientsConfigTest {

    @MockitoBean
    private ReactiveDiscoveryClient reactiveDiscoveryClient;

    @Autowired
    @Qualifier("leakWebClient")
    private WebClient leakWebClient;

    @Autowired
    @Qualifier("maintenanceWebClient")
    private WebClient maintenanceWebClient;

    @Autowired
    @Qualifier("buildingWebClient")
    private WebClient buildingWebClient;

    @Autowired
    @Qualifier("usersWebClient")
    private WebClient usersWebClient;

    @Test
    void allWebClientsUseEurekaServiceBaseUrlAndLoadBalancerFilter() {
        assertRequestUri(leakWebClient, "/api/leaks/{id}", "leak-123", "http://service-detection-fuites/api/leaks/leak-123");
        assertRequestUri(leakWebClient, "/api/leaks", null, "http://service-detection-fuites/api/leaks");
        assertRequestUri(maintenanceWebClient, "/api/maintenance-requests/{id}", 42L, "http://service-interventions/api/maintenance-requests/42");
        assertRequestUri(maintenanceWebClient, "/api/maintenance-requests", null, "http://service-interventions/api/maintenance-requests");
        assertRequestUri(buildingWebClient, "/graphql", null, "http://service-batiments/graphql");
        assertRequestUri(usersWebClient, "/api/users/{id}", 7L, "http://service-utilisateurs/api/users/7");

        // Verify UriBuilder lambda pattern used by UserClient preserves baseUrl host
        List<URI> uriBuilderResult = new ArrayList<>();
        WebClient probedUsers = usersWebClient.mutate()
                .filters(filters -> {
                    assertHasLoadBalancerFilter(filters);
                    filters.add(0, (request, next) -> {
                        uriBuilderResult.add(request.url());
                        return Mono.just(ClientResponse.create(HttpStatus.OK).body("{}").build());
                    });
                })
                .build();
        probedUsers.get()
                .uri(uriBuilder -> uriBuilder.path("/api/users")
                        .queryParam("role", "TECHNICIEN")
                        .queryParam("status", "ACTIVE")
                        .queryParam("size", 100)
                        .build())
                .retrieve()
                .toBodilessEntity()
                .block();
        assertThat(uriBuilderResult).containsExactly(
                URI.create("http://service-utilisateurs/api/users?role=TECHNICIEN&status=ACTIVE&size=100"));
    }

    @Test
    void loadBalancerFilterResolvesServiceDetectionFuitesHostThroughDiscoveryClient() {
        when(reactiveDiscoveryClient.getInstances("service-detection-fuites"))
                .thenReturn(Flux.just(new DefaultServiceInstance(
                        "service-detection-fuites-1", "service-detection-fuites", "127.0.0.1", 8084, false)));

        List<URI> resolvedByLoadBalancer = new ArrayList<>();
        WebClient probed = leakWebClient.mutate()
                // Appended after ReactorLoadBalancerExchangeFilterFunction so we verify the LB-rewritten URI
                .filter((request, next) -> {
                    resolvedByLoadBalancer.add(request.url());
                    return Mono.just(ClientResponse.create(HttpStatus.OK).body("{}").build());
                })
                .build();

        probed.get()
                .uri("/api/leaks/{id}", "leak-123")
                .retrieve()
                .toBodilessEntity()
                .block();

        assertThat(resolvedByLoadBalancer).containsExactly(URI.create("http://127.0.0.1:8084/api/leaks/leak-123"));
    }

    @Test
    void blankBaseUrlFallsBackToEurekaDefaultAndHostlessBaseUrlIsRejected() {
        IntegrationClientsConfig config = new IntegrationClientsConfig();
        ReactorClientHttpConnector connector = config.sparePartsHttpConnector("2500");

        List<URI> observedUris = new ArrayList<>();
        WebClient.Builder probeBuilder = WebClient.builder()
                .filter((request, next) -> {
                    observedUris.add(request.url());
                    return Mono.just(ClientResponse.create(HttpStatus.OK).body("{}").build());
                });

        WebClient fallbackLeakClient = config.leakWebClient(probeBuilder, "   ", "secret", connector);
        fallbackLeakClient.get().uri("/api/leaks/{id}", "99").retrieve().toBodilessEntity().block();
        assertThat(observedUris).containsExactly(URI.create("http://service-detection-fuites/api/leaks/99"));

        assertThatThrownBy(() -> config.leakWebClient(WebClient.builder(), "/api/leaks", "secret", connector))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Invalid load-balanced WebClient baseUrl");
    }

    private void assertRequestUri(WebClient client, String path, Object arg, String expectedUri) {
        List<URI> observedUris = new ArrayList<>();
        WebClient probed = client.mutate()
                .filters(filters -> {
                    assertHasLoadBalancerFilter(filters);
                    filters.add(0, (request, next) -> {
                        observedUris.add(request.url());
                        return Mono.just(ClientResponse.create(HttpStatus.OK).body("{}").build());
                    });
                })
                .build();

        WebClient.RequestHeadersSpec<?> spec = (arg == null)
                ? probed.get().uri(path)
                : probed.get().uri(path, arg);
        spec.retrieve().toBodilessEntity().block();

        assertThat(observedUris).containsExactly(URI.create(expectedUri));
        assertThat(observedUris.get(0).getHost()).isNotBlank();
    }

    private void assertHasLoadBalancerFilter(List<?> filters) {
        assertThat(filters)
                .anySatisfy(f -> assertThat(f.getClass().getName()).contains("LoadBalancerExchangeFilterFunction"));
    }
}
