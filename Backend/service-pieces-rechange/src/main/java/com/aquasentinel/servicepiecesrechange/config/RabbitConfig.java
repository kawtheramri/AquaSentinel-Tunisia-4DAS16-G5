package com.aquasentinel.servicepiecesrechange.config;

import com.aquasentinel.servicepiecesrechange.messaging.MessagingConstants;
import org.springframework.amqp.core.*;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(name = "app.messaging.enabled", havingValue = "true")
public class RabbitConfig {

    @Bean
    public TopicExchange aquasentinelExchange() {
        return ExchangeBuilder.topicExchange(MessagingConstants.EXCHANGE).durable(true).build();
    }

    @Bean
    public Queue leakDetectedQueue() {
        return QueueBuilder.durable(MessagingConstants.Q_LEAK_DETECTED).build();
    }

    @Bean
    public Queue maintenanceStatusQueue() {
        return QueueBuilder.durable(MessagingConstants.Q_MAINTENANCE_STATUS).build();
    }

    /** File d'audit : garde une copie de tous les evenements spareparts.* publies. */
    @Bean
    public Queue auditQueue() {
        return QueueBuilder.durable(MessagingConstants.Q_AUDIT).build();
    }

    @Bean
    public Binding auditBinding(Queue auditQueue, TopicExchange aquasentinelExchange) {
        return BindingBuilder.bind(auditQueue).to(aquasentinelExchange).with(MessagingConstants.RK_AUDIT);
    }

    @Bean
    public Binding leakDetectedBinding(Queue leakDetectedQueue, TopicExchange aquasentinelExchange) {
        return BindingBuilder.bind(leakDetectedQueue).to(aquasentinelExchange).with(MessagingConstants.RK_LEAK_DETECTED);
    }

    @Bean
    public Binding maintenanceStatusBinding(Queue maintenanceStatusQueue, TopicExchange aquasentinelExchange) {
        return BindingBuilder.bind(maintenanceStatusQueue).to(aquasentinelExchange).with(MessagingConstants.RK_MAINTENANCE_STATUS_CHANGED);
    }

    @Bean
    public Jackson2JsonMessageConverter jackson2JsonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }
}
