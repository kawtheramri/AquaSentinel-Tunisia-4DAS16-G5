package com.aquasentinel.servicedetectionfuites;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;

@EnableFeignClients
@SpringBootApplication
public class ServiceDetectionFuitesApplication {

    public static void main(String[] args) {
        SpringApplication.run(ServiceDetectionFuitesApplication.class, args);
    }

}
