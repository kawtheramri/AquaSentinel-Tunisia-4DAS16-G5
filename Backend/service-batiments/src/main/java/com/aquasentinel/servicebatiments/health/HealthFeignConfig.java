package com.aquasentinel.servicebatiments.health;

import feign.RequestInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableFeignClients(basePackages = "com.aquasentinel.servicebatiments.health.client")
public class HealthFeignConfig {

    /** Les microservices n'acceptent que la passerelle : chaque appel Feign porte le secret partagé. */
    @Bean
    public RequestInterceptor gatewaySecretInterceptor(
            @Value("${gateway.security.secret:aquasentinel-gateway-2026}") String secret) {
        return template -> template.header("X-Gateway-Secret", secret);
    }
}
