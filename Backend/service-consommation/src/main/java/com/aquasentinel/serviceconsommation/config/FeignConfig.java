package com.aquasentinel.serviceconsommation.config;

import feign.RequestInterceptor;
import feign.Retryer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class FeignConfig {

    // Building n'accepte que les appels qui portent le secret de la passerelle
    @Bean
    public RequestInterceptor gatewaySecretInterceptor(
            @Value("${gateway.security.secret:aquasentinel-gateway-2026}") String secret) {
        return template -> template.header("X-Gateway-Secret", secret);
    }

    // 3 essais en cas d'erreur reseau (instance arretee, connexion refusee)
    @Bean
    public Retryer feignRetryer() {
        return new Retryer.Default(200, 1000, 3);
    }
}
