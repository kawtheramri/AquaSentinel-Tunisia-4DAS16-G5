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
public class PartClient {
    private static final Logger log = LoggerFactory.getLogger(PartClient.class);
    private final RestClient restClient;

    public PartClient(@LoadBalanced @Qualifier("loadBalancedRestClientBuilder") RestClient.Builder builder,
                      @Value("${gateway.secret}") String gatewaySecret) {
        this.restClient = builder
                .baseUrl("http://service-pieces-rechange")
                .defaultHeader("X-Gateway-Secret", gatewaySecret)
                .build();
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> findByReference(String reference) {
        try {
            return restClient.get()
                    .uri("/api/parts/reference/{reference}", reference)
                    .retrieve()
                    .body(Map.class);
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404) {
                return null;
            }
            log.error("service-pieces-rechange a répondu {} : {}", ex.getStatusCode(), ex.getResponseBodyAsString());
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "Service pièces indisponible");
        } catch (RestClientException ex) {
            log.error("Appel à service-pieces-rechange impossible", ex);
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "Service pièces indisponible");
        }
    }
}