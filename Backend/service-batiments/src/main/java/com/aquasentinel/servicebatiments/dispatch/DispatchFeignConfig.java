package com.aquasentinel.servicebatiments.dispatch;

import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableFeignClients(basePackages = "com.aquasentinel.servicebatiments.dispatch.client")
public class DispatchFeignConfig {
}