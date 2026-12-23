package com.aquasentinel.servicefacturation.config;

import org.springframework.amqp.core.*;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitConfig {

    public static final String EXCHANGE = "aquasentinel.events";
    public static final String Q_MEASUREMENTS = "billing.measurement-recorded";
    public static final String Q_QUOTA_AUDIT = "billing.quota-audit";

    public static final String Q_LEAK_CONFIRMED = "billing.leak-confirmed";
    public static final String Q_LEAK_RESOLVED = "billing.leak-resolved";

    @Bean
    public Declarables leakDeclarables(TopicExchange eventsExchange) {
        Queue confirmed = withDlq(Q_LEAK_CONFIRMED);
        Queue resolved = withDlq(Q_LEAK_RESOLVED);
        return new Declarables(
                confirmed, new Queue(Q_LEAK_CONFIRMED + ".dlq", true),
                resolved, new Queue(Q_LEAK_RESOLVED + ".dlq", true),
                BindingBuilder.bind(confirmed).to(eventsExchange).with("leak.confirmed"),
                BindingBuilder.bind(resolved).to(eventsExchange).with("leak.resolved"));
    }

    private Queue withDlq(String name) {
        return QueueBuilder.durable(name)
                .deadLetterExchange("")
                .deadLetterRoutingKey(name + ".dlq")
                .build();
    }

    @Bean
    public TopicExchange eventsExchange() {
        return new TopicExchange(EXCHANGE, true, false);
    }

    // Les messages en échec après les tentatives vont dans la file .dlq
    @Bean
    public Queue measurementsQueue() {
        return QueueBuilder.durable(Q_MEASUREMENTS)
                .deadLetterExchange("")
                .deadLetterRoutingKey(Q_MEASUREMENTS + ".dlq")
                .build();
    }

    @Bean
    public Queue measurementsDlq() {
        return new Queue(Q_MEASUREMENTS + ".dlq", true);
    }

    // File de démonstration : garde une copie des alertes publiées
    @Bean
    public Queue quotaAuditQueue() {
        return new Queue(Q_QUOTA_AUDIT, true);
    }

    @Bean
    public Binding measurementsBinding() {
        return BindingBuilder.bind(measurementsQueue()).to(eventsExchange()).with("measurement.recorded");
    }

    @Bean
    public Binding quotaAuditBinding() {
        return BindingBuilder.bind(quotaAuditQueue()).to(eventsExchange()).with("billing.quota.#");
    }
}
