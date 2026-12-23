
package com.aquasentinel.servicefacturation.service;

import com.aquasentinel.servicefacturation.client.*;
import com.aquasentinel.servicefacturation.dto.BuildingVerificationDTO;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
public class BuildingVerificationService {

    private final BuildingGraphQLClient buildingClient;

    public BuildingVerificationService(BuildingGraphQLClient buildingClient) {
        this.buildingClient = buildingClient;
    }

    public BuildingVerificationDTO verifyBuilding(Long buildingId) {

        if (buildingId == null || buildingId <= 0) {
            throw new IllegalArgumentException(
                    "Identifiant du bâtiment invalide"
            );
        }

        String query = """
            query GetBuilding($id: ID!) {
                buildingById(id: $id) {
                    id
                    code
                    name
                    type
                    status
                    address
                    city
                    surfaceM2
                    occupantsCount
                    tariffCategory
                }
            }
            """;

        GraphQLRequest request = new GraphQLRequest(
                query,
                Map.of("id", buildingId.toString())
        );

        BuildingGraphQLResponse response =
                buildingClient.getBuilding(request);

        if (response == null) {
            throw new IllegalStateException(
                    "Aucune réponse du service Bâtiments"
            );
        }

        if (response.errors() != null && !response.errors().isEmpty()) {
            throw new IllegalStateException(
                    "Erreur GraphQL : " + response.errors().get(0).message()
            );
        }

        BuildingDTO building = response.data() == null
                ? null
                : response.data().get("buildingById");

        if (building == null) {
            return new BuildingVerificationDTO(
                    buildingId,
                    false,
                    false,
                    "Bâtiment introuvable",
                    null
            );
        }

        boolean active = "ACTIVE".equalsIgnoreCase(building.status());

        return new BuildingVerificationDTO(
                buildingId,
                true,
                active,
                active
                        ? "Bâtiment trouvé et actif"
                        : "Bâtiment trouvé mais inactif",
                building
        );
    }
}
