package com.example.userservice.config;

import feign.RequestInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Les autres microservices refusent les appels sans le header X-Gateway-Secret.
 * Cet intercepteur l'ajoute à chaque appel Feign sortant.
 */
@Configuration
public class FeignConfig {

    @Bean
    RequestInterceptor gatewaySecretInterceptor(@Value("${gateway.security.secret:aquasentinel-gateway-2026}") String secret) {
        return template -> template.header(GatewayOnlyFilter.HEADER, secret);
    }
}
