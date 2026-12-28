package com.aquasentinel.servicepiecesrechange.integration;

import com.aquasentinel.servicepiecesrechange.integration.dto.UserDto;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.List;
import java.util.Map;

@Component
@CircuitBreaker(name = "partsIntegration")
public class UserClient {

    private final WebClient webClient;

    public UserClient(@Qualifier("usersWebClient") WebClient webClient) {
        this.webClient = webClient;
    }

    public UserDto getUser(Long id) {
        return webClient.get()
                .uri("/api/users/{id}", id)
                .retrieve()
                .onStatus(s -> s.value() == 404, r -> Mono.error(new com.aquasentinel.servicepiecesrechange.exception.NotFoundException("Utilisateur introuvable: " + id)))
                .onStatus(HttpStatusCode::isError, r -> r.bodyToMono(String.class)
                        .defaultIfEmpty("erreur service-utilisateurs")
                        .map(msg -> new IllegalStateException("Appel service-utilisateurs echoue: " + msg)))
                .bodyToMono(UserDto.class)
                .block(Duration.ofSeconds(3));
    }

    /** Retourne les techniciens disponibles (best-effort: supporte une reponse Page ou List). */
    public List<UserDto> getAvailableTechnicians() {
        Map<?, ?> page = webClient.get()
                .uri(uriBuilder -> uriBuilder.path("/api/users")
                        .queryParam("role", "TECHNICIAN")
                        .queryParam("status", "ACTIVE")
                        .queryParam("size", 100)
                        .build())
                .retrieve()
                .onStatus(HttpStatusCode::isError, r -> r.bodyToMono(String.class)
                        .defaultIfEmpty("erreur service-utilisateurs")
                        .map(msg -> new IllegalStateException("Appel service-utilisateurs echoue: " + msg)))
                .bodyToMono(Map.class)
                .block(Duration.ofSeconds(3));

        if (page == null) return List.of();
        Object content = page.get("content");
        if (content instanceof List<?> list) {
            return list.stream().map(this::toUserDto).filter(u -> u != null && u.isAvailableTechnician()).toList();
        }
        // fallback if API returns plain list
        try {
            List<UserDto> direct = webClient.get()
                    .uri(uriBuilder -> uriBuilder.path("/api/users").queryParam("role", "TECHNICIAN").build())
                    .retrieve()
                    .bodyToMono(new ParameterizedTypeReference<List<UserDto>>() {})
                    .block(Duration.ofSeconds(3));
            return direct == null ? List.of() : direct.stream().filter(UserDto::isAvailableTechnician).toList();
        } catch (Exception e) {
            return List.of();
        }
    }

    @SuppressWarnings("unchecked")
    private UserDto toUserDto(Object o) {
        if (!(o instanceof Map<?, ?> m)) return null;
        Map<?, ?> tp = (Map<?, ?>) m.get("technicianProfile");
        UserDto.TechnicianProfileDto profile = null;
        if (tp != null) {
            profile = new UserDto.TechnicianProfileDto(
                    toLong(tp.get("id")), str(tp.get("speciality")), str(tp.get("serviceZone")), str(tp.get("availability")));
        }
        return new UserDto(toLong(m.get("id")), str(m.get("firstName")), str(m.get("lastName")),
                str(m.get("email")), str(m.get("status")), str(m.get("role")), profile);
    }
    private static String str(Object v) { return v == null ? null : String.valueOf(v); }
    private static Long toLong(Object v) { return v == null ? null : Long.valueOf(String.valueOf(v)); }
}
