package com.aquasentinel.servicebatiments.config;

import exception.BusinessException;
import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import graphql.schema.DataFetchingEnvironment;
import org.springframework.graphql.execution.DataFetcherExceptionResolverAdapter;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.stereotype.Component;

import java.util.Map;

// transforme une BusinessException en erreur GraphQL lisible (message + extensions.code)
// les autres exceptions gardent le comportement par defaut
@Component
public class GraphQlErrorResolver extends DataFetcherExceptionResolverAdapter {

    @Override
    protected GraphQLError resolveToSingleError(Throwable ex, DataFetchingEnvironment env) {
        if (!(ex instanceof BusinessException be)) {
            return null;
        }
        ErrorType type = switch (be.getCode()) {
            case BusinessException.NOT_FOUND -> ErrorType.NOT_FOUND;
            case BusinessException.SERVICE_UNAVAILABLE -> ErrorType.INTERNAL_ERROR;
            default -> ErrorType.BAD_REQUEST;
        };
        return GraphqlErrorBuilder.newError(env)
                .message(ex.getMessage())
                .errorType(type)
                .extensions(Map.of("code", be.getCode()))
                .build();
    }
}
