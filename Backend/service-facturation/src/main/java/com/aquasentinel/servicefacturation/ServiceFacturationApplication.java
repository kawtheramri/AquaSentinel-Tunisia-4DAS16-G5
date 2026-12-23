
package com.aquasentinel.servicefacturation;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;

@SpringBootApplication
@EnableFeignClients(basePackages = "com.aquasentinel.servicefacturation.client")
public class ServiceFacturationApplication {

    public static void main(String[] args) {
        SpringApplication.run(ServiceFacturationApplication.class, args);
    }
}
