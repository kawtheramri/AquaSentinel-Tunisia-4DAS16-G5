
package com.aquasentinel.servicefacturation.client;

import java.util.Map;

public record GraphQLRequest(
        String query,
        Map<String, Object> variables
) {}
