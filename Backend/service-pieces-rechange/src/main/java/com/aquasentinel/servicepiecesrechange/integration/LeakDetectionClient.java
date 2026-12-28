package com.aquasentinel.servicepiecesrechange.integration;

import com.aquasentinel.servicepiecesrechange.exception.NotFoundException;
import com.aquasentinel.servicepiecesrechange.integration.dto.LeakDetectionDto;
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
public class LeakDetectionClient {

    private final WebClient webClient;

    public LeakDetectionClient(@Qualifier("leakWebClient") WebClient webClient) {
        this.webClient = webClient;
    }

    public LeakDetectionDto getLeak(String id) {
        return webClient.get()
                .uri("/api/leaks/{id}", id)
                .retrieve()
                .onStatus(s -> s.value() == 404, r -> Mono.error(new NotFoundException("Fuite introuvable dans service-detection-fuites: " + id)))
                .onStatus(HttpStatusCode::isError, r -> r.bodyToMono(String.class)
                        .defaultIfEmpty("erreur service-detection-fuites")
                        .map(msg -> new IllegalStateException("Appel service-detection-fuites echoue: " + msg)))
                .bodyToMono(LeakDetectionDto.class)
                .block(Duration.ofSeconds(3));
    }

    public List<LeakDetectionDto> getActiveLeaks() {
        return webClient.get()
                .uri("/api/leaks")
                .retrieve()
                .onStatus(HttpStatusCode::isError, r -> r.bodyToMono(String.class)
                        .defaultIfEmpty("erreur service-detection-fuites")
                        .map(msg -> new IllegalStateException("Appel service-detection-fuites echoue: " + msg)))
                .bodyToMono(new ParameterizedTypeReference<List<LeakDetectionDto>>() {})
                .block(Duration.ofSeconds(4));
    }
}
