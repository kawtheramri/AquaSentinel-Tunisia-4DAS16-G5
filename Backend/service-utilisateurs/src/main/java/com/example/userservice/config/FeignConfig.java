package com.example.userservice.config;

import feign.RequestInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * Les autres microservices refusent les appels sans le header X-Gateway-Secret.
 * Cet intercepteur l'ajoute à chaque appel Feign sortant, avec le jeton JWT de l'utilisateur s'il existe.
 */
@Configuration
public class FeignConfig {

    @Bean
    RequestInterceptor gatewaySecretInterceptor(@Value("${gateway.security.secret:aquasentinel-gateway-2026}") String secret) {
        return template -> {
            template.header(GatewayOnlyFilter.HEADER, secret);
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication instanceof JwtAuthenticationToken jwtAuth) {
                template.header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtAuth.getToken().getTokenValue());
            }
        };
    }
}
