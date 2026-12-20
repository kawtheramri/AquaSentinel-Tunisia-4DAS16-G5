package com.aquasentinel.serviceconsommation.messaging;

import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// Water publie seulement : la file measurement.recorded appartient a Leak Detection
@Configuration
public class RabbitConfig {

    public static final String EXCHANGE = "aquasentinel.events";
    public static final String RK_MEASUREMENT_RECORDED = "measurement.recorded";

    @Bean
    public TopicExchange eventsExchange() {
        return new TopicExchange(EXCHANGE, true, false);
    }
}
