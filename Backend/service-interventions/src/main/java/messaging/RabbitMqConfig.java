package messaging;

import com.aquasentinel.serviceinterventions.config.RabbitJwtPropagation;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.config.RetryInterceptorBuilder;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.retry.RejectAndDontRequeueRecoverer;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.retry.interceptor.RetryOperationsInterceptor;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import java.util.HashMap;
import java.util.Map;

@Configuration
public class RabbitMqConfig {
    public static final String EXCHANGE="aquasentinel.events";
    public static final String LEAK_QUEUE="interventions.leak-alert-confirmed";
    public static final String PART_QUEUE="interventions.part-restocked";
    public static final String TECHNICIAN_UNAVAILABLE_QUEUE="interventions.technician-unavailable";
    public static final String TECHNICIAN_UNAVAILABLE_ROUTING_KEY="user.technician.unavailable";
    public static final String INTERVENTION_REASSIGNED_ROUTING_KEY="intervention.reassigned";
    public static final String MAINTENANCE_STATUS_CHANGED_ROUTING_KEY="maintenance.status.changed";
    @Bean TopicExchange aquaSentinelEventsExchange() { return new TopicExchange(EXCHANGE, true, false); }
    @Bean Queue leakAlertQueue() { return queueWithDlq(LEAK_QUEUE); }
    @Bean Queue leakAlertDlq() { return QueueBuilder.durable(LEAK_QUEUE+".dlq").build(); }
    @Bean Queue partRestockedQueue() { return queueWithDlq(PART_QUEUE); }
    @Bean Queue partRestockedDlq() { return QueueBuilder.durable(PART_QUEUE+".dlq").build(); }
    @Bean Queue technicianUnavailableQueue() { return queueWithDlq(TECHNICIAN_UNAVAILABLE_QUEUE); }
    @Bean Queue technicianUnavailableDlq() { return QueueBuilder.durable(TECHNICIAN_UNAVAILABLE_QUEUE+".dlq").build(); }
    @Bean Binding leakAlertBinding(@Qualifier("leakAlertQueue") Queue leakAlertQueue, TopicExchange aquaSentinelEventsExchange) {
        return BindingBuilder.bind(leakAlertQueue).to(aquaSentinelEventsExchange).with("leak.alert.confirmed");
    }
    @Bean Binding partRestockedBinding(@Qualifier("partRestockedQueue") Queue partRestockedQueue, TopicExchange aquaSentinelEventsExchange) {
        return BindingBuilder.bind(partRestockedQueue).to(aquaSentinelEventsExchange).with("part.restocked");
    }
    @Bean Binding technicianUnavailableBinding(@Qualifier("technicianUnavailableQueue") Queue technicianUnavailableQueue, TopicExchange aquaSentinelEventsExchange) {
        return BindingBuilder.bind(technicianUnavailableQueue).to(aquaSentinelEventsExchange).with(TECHNICIAN_UNAVAILABLE_ROUTING_KEY);
    }
    private Queue queueWithDlq(String name) {
        Map<String,Object> args=new HashMap<>(); args.put("x-dead-letter-exchange", ""); args.put("x-dead-letter-routing-key", name+".dlq");
        return QueueBuilder.durable(name).withArguments(args).build();
    }
    @Bean MessageConverter rabbitMessageConverter(ObjectMapper objectMapper) { return new Jackson2JsonMessageConverter(objectMapper); }
    @Bean RabbitTemplate rabbitTemplate(ConnectionFactory cf, MessageConverter converter) {
        RabbitTemplate template=new RabbitTemplate(cf); template.setMessageConverter(converter);
        template.setBeforePublishPostProcessors(RabbitJwtPropagation.publishPostProcessor());
        return template;
    }
    @Bean RetryOperationsInterceptor rabbitRetryInterceptor(
            @Value("${interventions.rabbit.retry.max-attempts:4}") int maxAttempts,
            @Value("${interventions.rabbit.retry.initial-interval:1000}") long initialInterval) {
        return RetryInterceptorBuilder.stateless().maxAttempts(maxAttempts)
                .backOffOptions(initialInterval, 2.0, 10000).recoverer(new RejectAndDontRequeueRecoverer()).build();
    }
    @Bean SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(
            ConnectionFactory cf, MessageConverter converter, RetryOperationsInterceptor retry,
            JwtDecoder jwtDecoder, JwtAuthenticationConverter jwtAuthConverter) {
        SimpleRabbitListenerContainerFactory factory=new SimpleRabbitListenerContainerFactory();
        factory.setConnectionFactory(cf); factory.setMessageConverter(converter);
        factory.setAdviceChain(RabbitJwtPropagation.listenerAdvice(jwtDecoder, jwtAuthConverter), retry);
        factory.setDefaultRequeueRejected(false);
        return factory;
    }
}
