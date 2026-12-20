package com.aquasentinel.servicebatiments.lifecycle;

import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Configuration;

// le header X-Gateway-Secret est deja ajoute par l'intercepteur de HealthFeignConfig
@Configuration
@EnableFeignClients(basePackages = "com.aquasentinel.servicebatiments.lifecycle.client")
public class LifecycleFeignConfig {
}
