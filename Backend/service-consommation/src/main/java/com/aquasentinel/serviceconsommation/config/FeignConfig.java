package com.aquasentinel.serviceconsommation.config;

import feign.RequestInterceptor;
import feign.Retryer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

@Configuration
public class FeignConfig {

    // Building n'accepte que les appels qui portent le secret de la passerelle
    @Bean
    public RequestInterceptor gatewaySecretInterceptor(
            @Value("${gateway.security.secret:aquasentinel-gateway-2026}") String secret) {
        return template -> {
            template.header("X-Gateway-Secret", secret);
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication instanceof JwtAuthenticationToken jwtAuth) {
                template.header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtAuth.getToken().getTokenValue());
            }
        };
    }

    // 3 essais en cas d'erreur reseau (instance arretee, connexion refusee)
    @Bean
    public Retryer feignRetryer() {
        return new Retryer.Default(200, 1000, 3);
    }
}
