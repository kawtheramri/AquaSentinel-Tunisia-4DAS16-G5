package com.aquasentinel.servicepiecesrechange.integration;

import com.aquasentinel.servicepiecesrechange.exception.NotFoundException;
import com.aquasentinel.servicepiecesrechange.integration.dto.BuildingDto;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.Map;

@Component
@CircuitBreaker(name = "partsIntegration")
public class BuildingClient {

    private final WebClient webClient;

    public BuildingClient(@Qualifier("buildingWebClient") WebClient webClient) {
        this.webClient = webClient;
    }

    public BuildingDto getBuilding(Long id) {
        String query = "query($id: ID!) { buildingById(id: $id) { id code name type status address city surfaceM2 occupantsCount tariffCategory } }";
        Map<String, Object> body = Map.of("query", query, "variables", Map.of("id", id));

        Map<?, ?> response = webClient.post()
                .uri("/graphql")
                .bodyValue(body)
                .retrieve()
                .onStatus(HttpStatusCode::isError, r -> r.bodyToMono(String.class)
                        .defaultIfEmpty("erreur service-batiments")
                        .map(msg -> new IllegalStateException("Appel service-batiments echoue: " + msg)))
                .bodyToMono(Map.class)
                .block(Duration.ofSeconds(3));

        if (response == null) throw new IllegalStateException("Reponse GraphQL vide de service-batiments");
        Object errors = response.get("errors");
        if (errors != null) throw new IllegalStateException("Erreur GraphQL service-batiments: " + errors);
        Object dataObj = response.get("data");
        if (!(dataObj instanceof Map<?, ?> data)) throw new NotFoundException("Batiment introuvable: " + id);
        Object b = data.get("buildingById");
        if (!(b instanceof Map<?, ?> m)) throw new NotFoundException("Batiment introuvable: " + id);

        return new BuildingDto(
                toLong(m.get("id")),
                toStr(m.get("code")),
                toStr(m.get("name")),
                toStr(m.get("type")),
                toStr(m.get("status")),
                toStr(m.get("address")),
                toStr(m.get("city")),
                toDouble(m.get("surfaceM2")),
                toInt(m.get("occupantsCount")),
                toStr(m.get("tariffCategory"))
        );
    }

    private static String toStr(Object v) { return v == null ? null : String.valueOf(v); }
    private static Long toLong(Object v) { return v == null ? null : Long.valueOf(String.valueOf(v)); }
    private static Integer toInt(Object v) { return v == null ? null : ((Number) v).intValue(); }
    private static Double toDouble(Object v) { return v == null ? null : ((Number) v).doubleValue(); }
}
