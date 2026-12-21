package com.example.userservice.messaging;

import org.springframework.amqp.core.*;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Topologie RabbitMQ du User Service (même exchange topic que les autres services).
 *
 * Publie  : user.deactivated, user.technician.unavailable
 * Consomme: intervention.ready, intervention.reassigned, intervention.completed
 *           -> file utilisateurs.intervention-events (+ DLQ)
 */
@Configuration
public class UserRabbitConfig {

    public static final String EXCHANGE = "aquasentinel.events";

    public static final String RK_USER_DEACTIVATED = "user.deactivated";
    public static final String RK_TECHNICIAN_UNAVAILABLE = "user.technician.unavailable";

    public static final String RK_INTERVENTION_READY = "intervention.ready";
    public static final String RK_INTERVENTION_REASSIGNED = "intervention.reassigned";
    public static final String RK_INTERVENTION_COMPLETED = "intervention.completed";

    public static final String Q_INTERVENTION_EVENTS = "utilisateurs.intervention-events";
    public static final String Q_INTERVENTION_EVENTS_DLQ = Q_INTERVENTION_EVENTS + ".dlq";
    public static final String Q_AUDIT = "utilisateurs.audit";

    @Bean
    TopicExchange aquasentinelEventsExchange() {
        return new TopicExchange(EXCHANGE, true, false);
    }

    @Bean
    Queue interventionEventsQueue() {
        return QueueBuilder.durable(Q_INTERVENTION_EVENTS)
                .withArgument("x-dead-letter-exchange", "")
                .withArgument("x-dead-letter-routing-key", Q_INTERVENTION_EVENTS_DLQ)
                .build();
    }

    @Bean
    Queue interventionEventsDlq() {
        return QueueBuilder.durable(Q_INTERVENTION_EVENTS_DLQ).build();
    }

    @Bean
    Binding interventionReadyBinding() {
        return BindingBuilder.bind(interventionEventsQueue()).to(aquasentinelEventsExchange()).with(RK_INTERVENTION_READY);
    }

    @Bean
    Binding interventionReassignedBinding() {
        return BindingBuilder.bind(interventionEventsQueue()).to(aquasentinelEventsExchange()).with(RK_INTERVENTION_REASSIGNED);
    }

    @Bean
    Binding interventionCompletedBinding() {
        return BindingBuilder.bind(interventionEventsQueue()).to(aquasentinelEventsExchange()).with(RK_INTERVENTION_COMPLETED);
    }

    /** Copie de tous les événements user.* (visible dans l'interface RabbitMQ pour la démo). */
    @Bean
    Queue userAuditQueue() {
        return new Queue(Q_AUDIT, true);
    }

    @Bean
    Binding userAuditBinding() {
        return BindingBuilder.bind(userAuditQueue()).to(aquasentinelEventsExchange()).with("user.#");
    }
}
