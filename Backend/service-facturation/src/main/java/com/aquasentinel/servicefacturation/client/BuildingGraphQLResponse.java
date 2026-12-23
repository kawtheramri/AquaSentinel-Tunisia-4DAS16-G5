
package com.aquasentinel.servicefacturation.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;
import java.util.Map;

@JsonIgnoreProperties(ignoreUnknown = true)
public record BuildingGraphQLResponse(
        Map<String, BuildingDTO> data,
        List<GraphQLError> errors
) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record GraphQLError(String message) {}
}
