package com.aquasentinel.servicedetectionfuites.messaging;

import org.springframework.amqp.core.*;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitConfig {

    public static final String EXCHANGE = "aquasentinel.events";
    public static final String Q_MEASUREMENTS = "leak-detection.measurement-recorded";
    public static final String Q_INTERVENTIONS = "leak-detection.intervention-completed";
    public static final String Q_AUDIT = "leak-detection.audit";

    @Bean
    public TopicExchange eventsExchange() {
        return new TopicExchange(EXCHANGE, true, false);
    }

    @Bean
    public Queue measurementsQueue() {
        return new Queue(Q_MEASUREMENTS, true);
    }

    @Bean
    public Queue interventionsQueue() {
        return new Queue(Q_INTERVENTIONS, true);
    }

    /** File d'audit : garde une copie de tous les événements leak.* publiés (pour la démonstration). */
    @Bean
    public Queue auditQueue() {
        return new Queue(Q_AUDIT, true);
    }

    @Bean
    public Binding measurementsBinding() {
        return BindingBuilder.bind(measurementsQueue()).to(eventsExchange()).with("measurement.recorded");
    }

    @Bean
    public Binding interventionsBinding() {
        return BindingBuilder.bind(interventionsQueue()).to(eventsExchange()).with("intervention.completed");
    }

    @Bean
    public Binding auditBinding() {
        return BindingBuilder.bind(auditQueue()).to(eventsExchange()).with("leak.#");
    }
}
