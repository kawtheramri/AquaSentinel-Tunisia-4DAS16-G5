package client;

import exception.BusinessException;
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
public class LeakDetectionClient {
    private static final Logger log = LoggerFactory.getLogger(LeakDetectionClient.class);
    private final RestClient restClient;

    public LeakDetectionClient(@LoadBalanced @Qualifier("loadBalancedRestClientBuilder") RestClient.Builder builder,
                               @Value("${gateway.secret}") String gatewaySecret) {
        this.restClient = builder
                .baseUrl("http://service-detection-fuites")
                .defaultHeader("X-Gateway-Secret", gatewaySecret)
                .build();
    }

    public Map<String, Object> findById(String id) {
        try {
            return restClient.get().uri("/api/leaks/{id}", id).retrieve().body(Map.class);
        } catch (RestClientResponseException ex) {
            log.error("service-detection-fuites a répondu {} : {}", ex.getStatusCode(), ex.getResponseBodyAsString());
            if (ex.getStatusCode().value() == 404) {
                throw new BusinessException(HttpStatus.NOT_FOUND, "Alerte inconnue: " + id);
            }
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "Service de détection des fuites indisponible");
        } catch (RestClientException ex) {
            log.error("Appel à service-detection-fuites impossible", ex);
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "Service de détection des fuites indisponible");
        }
    }
}