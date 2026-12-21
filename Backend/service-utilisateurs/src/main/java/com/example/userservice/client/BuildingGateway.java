package com.example.userservice.client;

import com.example.userservice.dto.Remote;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Optional;

/** Petite façade au-dessus du client GraphQL : construit la requête et lit la réponse. */
@Component
public class BuildingGateway {

    private static final String BUILDING_BY_ID =
            "query($id: ID!) { buildingById(id: $id) { id code name city status occupantsCount } }";

    private final BuildingGraphqlClient client;

    public BuildingGateway(BuildingGraphqlClient client) { this.client = client; }

    public Optional<Remote.Building> findById(Long id) {
        JsonNode response = client.query(Map.of("query", BUILDING_BY_ID, "variables", Map.of("id", String.valueOf(id))));
        JsonNode node = response == null ? null : response.path("data").path("buildingById");
        if (node == null || node.isMissingNode() || node.isNull()) return Optional.empty();
        return Optional.of(new Remote.Building(
                node.path("id").asLong(),
                node.path("code").asText(null),
                node.path("name").asText(null),
                node.path("city").asText(null),
                node.path("status").asText(null),
                node.path("occupantsCount").isNumber() ? node.path("occupantsCount").asInt() : null));
    }
}
