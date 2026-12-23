package com.aquasentinel.servicefacturation.config;

import feign.RequestInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class FeignConfig {

    // Les autres services refusent (403) tout appel sans cet en-tête
    @Bean
    public RequestInterceptor gatewaySecretInterceptor(
            @Value("${gateway.security.secret:aquasentinel-gateway-2026}") String secret) {
        return template -> template.header("X-Gateway-Secret", secret);
    }
}
