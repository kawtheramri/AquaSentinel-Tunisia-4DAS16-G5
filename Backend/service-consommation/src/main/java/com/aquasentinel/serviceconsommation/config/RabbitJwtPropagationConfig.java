package com.aquasentinel.serviceconsommation.config;

import org.aopalliance.aop.Advice;
import org.aopalliance.intercept.MethodInterceptor;
import org.aopalliance.intercept.MethodInvocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Propagation du jeton JWT dans les appels asynchrones (RabbitMQ) :
 * - a la publication : copie Authorization depuis le SecurityContext vers l'en-tete du message ;
 * - a la reception : restaure le SecurityContext a partir de l'en-tete Authorization du message.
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

    /** Installe l'advice sur la factory de listeners (auto-configuree ou custom). */
    @Bean
    static BeanPostProcessor jwtRabbitListenerFactoryPostProcessor(
            ObjectProvider<JwtDecoder> jwtDecoder,
            ObjectProvider<JwtAuthenticationConverter> jwtAuthConverter) {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) {
                if (bean instanceof SimpleRabbitListenerContainerFactory factory) {
                    // on ajoute l'advice JWT devant les autres pour garder les 3 tentatives (retry)
                    List<Advice> chain = new ArrayList<>();
                    chain.add(jwtListenerAdvice(jwtDecoder.getObject(), jwtAuthConverter.getObject()));
                    if (factory.getAdviceChain() != null) {
                        chain.addAll(Arrays.asList(factory.getAdviceChain()));
                    }
                    factory.setAdviceChain(chain.toArray(new Advice[0]));
                }
                return bean;
            }
        };
    }

    public static MethodInterceptor jwtListenerAdvice(
            JwtDecoder jwtDecoder, JwtAuthenticationConverter jwtAuthConverter) {
        return new MethodInterceptor() {
            @Override
            public Object invoke(MethodInvocation invocation) throws Throwable {
                Message message = Arrays.stream(invocation.getArguments())
                        .filter(Message.class::isInstance)
                        .map(Message.class::cast)
                        .findFirst()
                        .orElse(null);
                Object raw = message != null
                        ? message.getMessageProperties().getHeader(AUTH_HEADER) : null;
                SecurityContext previous = SecurityContextHolder.getContext();
                try {
                    SecurityContextHolder.clearContext();
                    if (raw instanceof String authorization && authorization.startsWith("Bearer ")) {
                        try {
                            Jwt jwt = jwtDecoder.decode(authorization.substring(7));
                            SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(
                                    jwt, jwtAuthConverter.convert(jwt).getAuthorities()));
                        } catch (JwtException e) {
                            // jeton expire ou invalide : l'evenement est traite sans utilisateur
                            log.warn("Jeton RabbitMQ refuse : {}", e.getMessage());
                        }
                    }
                    return invocation.proceed();
                } finally {
                    SecurityContextHolder.setContext(previous);
                }
            }
        };
    }
}