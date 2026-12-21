package client;

import exception.BusinessException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import java.util.Map;

@Component
public class BuildingClient {
    private final RestClient restClient;
    public BuildingClient(@LoadBalanced @Qualifier("loadBalancedRestClientBuilder") RestClient.Builder builder) { this.restClient = builder.baseUrl("http://service-batiments").build(); }
    @SuppressWarnings("unchecked")
    public Map<String,Object> findById(Long id) {
        try {
            Map<String,Object> response = restClient.post().uri("/graphql")
                    .body(Map.of("query", "query($id: ID!) { buildingById(id: $id) { id name type status } }", "variables", Map.of("id", id)))
                    .retrieve().body(Map.class);
            if (response != null && response.get("errors") instanceof java.util.List<?> errors && !errors.isEmpty())
                throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "Erreur GraphQL du service bâtiments");
            Object data = response == null ? null : response.get("data");
            Object building = data instanceof Map<?,?> map ? map.get("buildingById") : null;
            return building instanceof Map<?,?> map ? (Map<String,Object>) map : null;
        } catch (BusinessException ex) { throw ex; }
        catch (RestClientException ex) { throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "Service bâtiments indisponible"); }
    }
}
