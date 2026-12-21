package client;

import exception.BusinessException;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Component
public class UserClient {
    private static final Logger log = LoggerFactory.getLogger(UserClient.class);
    private final RestClient restClient;

    public UserClient(@LoadBalanced @Qualifier("loadBalancedRestClientBuilder") RestClient.Builder builder,
                      @Value("${gateway.secret}") String gatewaySecret) {
        this.restClient = builder
                .baseUrl("http://service-utilisateurs")
                .defaultHeader("X-Gateway-Secret", gatewaySecret)
                .build();
    }

    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> availableTechnicians() {
        try {
            Map<String, Object> page = restClient.get()
                    .uri("/api/users?role=TECHNICIAN&status=ACTIVE&page=0&size=100")
                    .retrieve()
                    .body(Map.class);
            Object content = page == null ? null : page.get("content");
            if (!(content instanceof List<?> list)) {
                throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "Réponse utilisateurs invalide");
            }
            return list.stream()
                    .filter(Map.class::isInstance)
                    .map(v -> (Map<String, Object>) v)
                    .filter(u -> u.get("technicianProfile") instanceof Map<?, ?> p
                            && "AVAILABLE".equalsIgnoreCase(String.valueOf(p.get("availability"))))
                    .toList();
        } catch (RestClientResponseException ex) {
            log.error("service-utilisateurs a répondu {} : {}", ex.getStatusCode(), ex.getResponseBodyAsString());
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "Service utilisateurs indisponible");
        } catch (RestClientException ex) {
            log.error("Appel à service-utilisateurs impossible", ex);
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "Service utilisateurs indisponible");
        }
    }
}