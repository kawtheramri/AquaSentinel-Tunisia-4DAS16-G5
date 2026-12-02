package com.aquasentinel.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.loadbalancer.annotation.LoadBalancerClient;
import com.aquasentinel.gateway.loadbalancer.RandomLoadBalancerConfig;
import org.springframework.cloud.loadbalancer.annotation.LoadBalancerClients;
import com.aquasentinel.gateway.loadbalancer.WeightedLoadBalancerConfig;



@SpringBootApplication
@LoadBalancerClients({
        @LoadBalancerClient(name = "service-detection-fuites", configuration = RandomLoadBalancerConfig.class),
        @LoadBalancerClient(name = "service-pieces-rechange", configuration = WeightedLoadBalancerConfig.class)
})
public class GatewayApplication {
    public static void main(String[] args) {
        SpringApplication.run(GatewayApplication.class, args);
    }
}