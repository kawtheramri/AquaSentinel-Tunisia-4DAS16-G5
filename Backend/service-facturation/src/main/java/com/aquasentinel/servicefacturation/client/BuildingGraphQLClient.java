
package com.aquasentinel.servicefacturation.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.http.MediaType;

@FeignClient(name = "service-batiments")
public interface BuildingGraphQLClient {

    @PostMapping(
            value = "/graphql",
            consumes = MediaType.APPLICATION_JSON_VALUE
    )
    BuildingGraphQLResponse getBuilding(
            @RequestBody GraphQLRequest request
    );
}
