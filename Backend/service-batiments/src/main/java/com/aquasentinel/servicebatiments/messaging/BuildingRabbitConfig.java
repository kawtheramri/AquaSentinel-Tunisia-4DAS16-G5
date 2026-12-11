package com.aquasentinel.servicebatiments.messaging;

import org.springframework.amqp.core.*;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class BuildingRabbitConfig {

    public static final String EXCHANGE = "aquasentinel.events";   // meme exchange que les autres services
    public static final String DLX = "aquasentinel.dlx";

    public static final String RK_BUILDING_UPDATED = "building.updated";
    public static final String RK_USER_DEACTIVATED = "user.deactivated";

    public static final String Q_AUDIT = "building.audit";
    public static final String Q_USER_DEACTIVATED = "building.user-deactivated";
    public static final String Q_USER_DEACTIVATED_DLQ = "building.user-deactivated.dlq";

    @Bean
    public TopicExchange buildingEventsExchange() {
        return new TopicExchange(EXCHANGE, true, false);
    }

    @Bean
    public DirectExchange buildingDeadLetterExchange() {
        return new DirectExchange(DLX, true, false);
    }

    // copie de tous les evenements building.* (pour la demo dans l'interface RabbitMQ)
    @Bean
    public Queue buildingAuditQueue() {
        return new Queue(Q_AUDIT, true);
    }

    @Bean
    public Binding buildingAuditBinding() {
        return BindingBuilder.bind(buildingAuditQueue()).to(buildingEventsExchange()).with("building.#");
    }

    // apres 3 echecs le message part dans la DLQ
    @Bean
    public Queue userDeactivatedQueue() {
        return QueueBuilder.durable(Q_USER_DEACTIVATED)
                .withArgument("x-dead-letter-exchange", DLX)
                .withArgument("x-dead-letter-routing-key", Q_USER_DEACTIVATED_DLQ)
                .build();
    }

    @Bean
    public Binding userDeactivatedBinding() {
        return BindingBuilder.bind(userDeactivatedQueue()).to(buildingEventsExchange()).with(RK_USER_DEACTIVATED);
    }

    @Bean
    public Queue userDeactivatedDlq() {
        return new Queue(Q_USER_DEACTIVATED_DLQ, true);
    }

    @Bean
    public Binding userDeactivatedDlqBinding() {
        return BindingBuilder.bind(userDeactivatedDlq()).to(buildingDeadLetterExchange()).with(Q_USER_DEACTIVATED_DLQ);
    }
}
