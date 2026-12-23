package com.aquasentinel.serviceconsommation.messaging;

import org.springframework.amqp.core.*;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// Water publie measurement.recorded (A1) et ecoute building.updated (A2) et leak.resolved (A3)
@Configuration
public class RabbitConfig {

    public static final String EXCHANGE = "aquasentinel.events";
    public static final String RK_MEASUREMENT_RECORDED = "measurement.recorded";

    public static final String DLX = "aquasentinel.dlx";   // deja utilise par Building
    public static final String Q_BUILDING_UPDATED = "water.building-updated";
    public static final String Q_LEAK_RESOLVED = "water.leak-resolved";
    public static final String Q_DLQ = "water.dlq";

    @Bean
    public TopicExchange eventsExchange() {
        return new TopicExchange(EXCHANGE, true, false);
    }

    @Bean
    public DirectExchange deadLetterExchange() {
        return new DirectExchange(DLX, true, false);
    }

    @Bean
    public Queue buildingUpdatedQueue() {
        return queueWithDlq(Q_BUILDING_UPDATED);
    }

    @Bean
    public Queue leakResolvedQueue() {
        return queueWithDlq(Q_LEAK_RESOLVED);
    }

    @Bean
    public Queue waterDlq() {
        return new Queue(Q_DLQ, true);
    }

    @Bean
    public Binding buildingUpdatedBinding() {
        return BindingBuilder.bind(buildingUpdatedQueue()).to(eventsExchange()).with("building.updated");
    }

    @Bean
    public Binding leakResolvedBinding() {
        return BindingBuilder.bind(leakResolvedQueue()).to(eventsExchange()).with("leak.resolved");
    }

    @Bean
    public Binding waterDlqBinding() {
        return BindingBuilder.bind(waterDlq()).to(deadLetterExchange()).with(Q_DLQ);
    }

    private Queue queueWithDlq(String name) {
        return QueueBuilder.durable(name)
                .withArgument("x-dead-letter-exchange", DLX)
                .withArgument("x-dead-letter-routing-key", Q_DLQ)
                .build();
    }
}
