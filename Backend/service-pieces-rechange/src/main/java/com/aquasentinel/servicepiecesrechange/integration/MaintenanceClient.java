package com.aquasentinel.servicepiecesrechange.integration;

import com.aquasentinel.servicepiecesrechange.exception.NotFoundException;
import com.aquasentinel.servicepiecesrechange.integration.dto.MaintenanceRequestDto;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.List;

@Component
@CircuitBreaker(name = "partsIntegration")
public class MaintenanceClient {

    private final WebClient webClient;

    public MaintenanceClient(@Qualifier("maintenanceWebClient") WebClient webClient) {
        this.webClient = webClient;
    }

    public MaintenanceRequestDto getRequest(Long id) {
        return webClient.get()
                .uri("/api/maintenance-requests/{id}", id)
                .retrieve()
                .onStatus(s -> s.value() == 404, r -> Mono.error(new NotFoundException("Intervention introuvable dans service-interventions: " + id)))
                .onStatus(HttpStatusCode::isError, r -> r.bodyToMono(String.class)
                        .defaultIfEmpty("erreur service-interventions")
                        .map(msg -> new IllegalStateException("Appel service-interventions echoue: " + msg)))
                .bodyToMono(MaintenanceRequestDto.class)
                .block(Duration.ofSeconds(3));
    }

    public List<MaintenanceRequestDto> getAll() {
        List<MaintenanceRequestDto> list = webClient.get()
                .uri("/api/maintenance-requests")
                .retrieve()
                .onStatus(HttpStatusCode::isError, r -> r.bodyToMono(String.class)
                        .defaultIfEmpty("erreur service-interventions")
                        .map(msg -> new IllegalStateException("Appel service-interventions echoue: " + msg)))
                .bodyToMono(new ParameterizedTypeReference<List<MaintenanceRequestDto>>() {})
                .block(Duration.ofSeconds(4));
        return list == null ? List.of() : list;
    }
}
