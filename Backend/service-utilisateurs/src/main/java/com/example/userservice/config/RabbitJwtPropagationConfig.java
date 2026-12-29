package com.example.userservice.config;

import org.aopalliance.aop.Advice;
import org.aopalliance.intercept.MethodInterceptor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.amqp.RabbitTemplateCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.Arrays;
import java.util.stream.Stream;

/**
 * Propagation du jeton JWT dans les appels asynchrones (RabbitMQ) :
 * - à la publication : copie le jeton du SecurityContext dans l'en-tête Authorization du message ;
 * - à la réception : restaure le SecurityContext à partir de cet en-tête.
 */
@Configuration
public class RabbitJwtPropagationConfig {

    public static final String AUTH_HEADER = "Authorization";

    private static final Logger log = LoggerFactory.getLogger(RabbitJwtPropagationConfig.class);

    @Bean
    RabbitTemplateCustomizer jwtRabbitTemplateCustomizer() {
        return template -> template.setBeforePublishPostProcessors(message -> {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication instanceof JwtAuthenticationToken jwtAuth) {
                message.getMessageProperties().setHeader(AUTH_HEADER,
                        "Bearer " + jwtAuth.getToken().getTokenValue());
            }
            return message;
        });
    }

    /**
     * Ajoute la lecture du jeton DEVANT la chaîne existante : Spring Boot y a déjà mis
     * les 3 tentatives (spring.rabbitmq.listener.simple.retry), il ne faut pas les écraser.
     */
    @Bean
    static BeanPostProcessor jwtRabbitListenerFactoryPostProcessor(
            ObjectProvider<JwtDecoder> jwtDecoder,
            ObjectProvider<JwtAuthenticationConverter> jwtAuthConverter) {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) {
                if (bean instanceof SimpleRabbitListenerContainerFactory factory) {
                    Advice jwtAdvice = jwtListenerAdvice(jwtDecoder.getObject(), jwtAuthConverter.getObject());
                    Advice[] existing = factory.getAdviceChain();
                    factory.setAdviceChain(existing == null
                            ? new Advice[]{jwtAdvice}
                            : Stream.concat(Stream.of(jwtAdvice), Arrays.stream(existing)).toArray(Advice[]::new));
                }
                return bean;
            }
        };
    }

    static MethodInterceptor jwtListenerAdvice(JwtDecoder jwtDecoder, JwtAuthenticationConverter jwtAuthConverter) {
        return invocation -> {
            SecurityContext previous = SecurityContextHolder.getContext();
            try {
                SecurityContextHolder.clearContext();
                String authorization = authorizationHeader(invocation.getArguments());
                if (authorization != null && authorization.startsWith("Bearer ")) {
                    authenticate(authorization.substring(7), jwtDecoder, jwtAuthConverter);
                }
                return invocation.proceed();
            } finally {
                SecurityContextHolder.setContext(previous);
            }
        };
    }

    private static String authorizationHeader(Object[] arguments) {
        return Arrays.stream(arguments)
                .filter(Message.class::isInstance)
                .map(Message.class::cast)
                .findFirst()
                .map(message -> message.getMessageProperties().getHeader(AUTH_HEADER))
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .orElse(null);
    }

    /** Jeton expiré ou invalide : l'événement est traité sans utilisateur, le message n'est pas relu. */
    private static void authenticate(String tokenValue, JwtDecoder jwtDecoder,
                                     JwtAuthenticationConverter jwtAuthConverter) {
        try {
            Jwt jwt = jwtDecoder.decode(tokenValue);
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(jwtAuthConverter.convert(jwt));
            SecurityContextHolder.setContext(context);
            log.info("Jeton JWT recu par RabbitMQ, utilisateur = {}", jwt.getClaimAsString("preferred_username"));
        } catch (JwtException e) {
            log.warn("Jeton RabbitMQ refuse : {}", e.getMessage());
        }
    }
}
