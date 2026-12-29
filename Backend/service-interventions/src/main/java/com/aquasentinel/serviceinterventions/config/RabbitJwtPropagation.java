package com.aquasentinel.serviceinterventions.config;

import org.aopalliance.intercept.MethodInterceptor;
import org.aopalliance.intercept.MethodInvocation;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.Arrays;

/** Propagation du jeton JWT dans les messages Rabbit publies et recus. */
public final class RabbitJwtPropagation {

    public static final String AUTH_HEADER = "Authorization";

    private RabbitJwtPropagation() { }

    public static MessagePostProcessor publishPostProcessor() {
        return message -> {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication instanceof JwtAuthenticationToken jwtAuth) {
                message.getMessageProperties().setHeader(AUTH_HEADER,
                        "Bearer " + jwtAuth.getToken().getTokenValue());
            }
            return message;
        };
    }

    public static MethodInterceptor listenerAdvice(
            JwtDecoder jwtDecoder, JwtAuthenticationConverter jwtAuthConverter) {
        return new MethodInterceptor() {
            @Override
            public Object invoke(MethodInvocation invocation) throws Throwable {
                Message message = Arrays.stream(invocation.getArguments())
                        .filter(Message.class::isInstance)
                        .map(Message.class::cast)
                        .findFirst()
                        .orElse(null);
                Object raw = message != null
                        ? message.getMessageProperties().getHeader(AUTH_HEADER) : null;
                SecurityContext previous = SecurityContextHolder.getContext();
                try {
                    if (raw instanceof String authorization && authorization.startsWith("Bearer ")) {
                        Jwt jwt = jwtDecoder.decode(authorization.substring(7));
                        SecurityContextHolder.getContext().setAuthentication(
                                new JwtAuthenticationToken(jwt, jwtAuthConverter.convert(jwt).getAuthorities()));
                    } else {
                        SecurityContextHolder.clearContext();
                    }
                    return invocation.proceed();
                } finally {
                    SecurityContextHolder.setContext(previous);
                }
            }
        };
    }
}
