package com.example.userservice;

import com.example.userservice.config.GatewayOnlyFilter;
import org.aopalliance.aop.Advice;
import org.aopalliance.intercept.MethodInterceptor;
import org.aopalliance.intercept.MethodInvocation;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Sécurité JWT du service (Keycloak est simulé : aucun réseau nécessaire). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityIntegrationTest {

    private static final String SECRET = "aquasentinel-gateway-2026";

    @Autowired MockMvc mvc;
    @Autowired SimpleRabbitListenerContainerFactory listenerFactory;
    @MockitoBean JwtDecoder jwtDecoder;

    private void acceptToken() {
        when(jwtDecoder.decode("bon")).thenReturn(Jwt.withTokenValue("bon").header("alg", "RS256")
                .subject("1").claim("preferred_username", "tech1")
                .claim("realm_access", Map.of("roles", List.of("TECHNICIEN"))).build());
    }

    @Test
    void sansJetonNiSecretRefuse() throws Exception {
        mvc.perform(get("/api/users")).andExpect(status().isUnauthorized());
    }

    @Test
    void appelInterneAvecSecretAccepte() throws Exception {
        mvc.perform(get("/api/users").header(GatewayOnlyFilter.HEADER, SECRET)).andExpect(status().isOk());
    }

    @Test
    void jetonFalsifieRefuseMemeAvecLeSecret() throws Exception {
        when(jwtDecoder.decode("faux")).thenThrow(new BadJwtException("signature invalide"));
        mvc.perform(get("/api/users").header(GatewayOnlyFilter.HEADER, SECRET)
                .header("Authorization", "Bearer faux")).andExpect(status().isUnauthorized());
    }

    @Test
    void jetonTechnicienAccepte() throws Exception {
        acceptToken();
        mvc.perform(get("/api/users").header("Authorization", "Bearer bon")).andExpect(status().isOk());
    }

    @Test
    void lesTentativesRabbitSontConservees() {
        assertEquals(2, listenerFactory.getAdviceChain().length, "jeton + 3 tentatives");
    }

    @Test
    void jetonRabbitValideDonneUnUtilisateurAvecSesRoles() throws Throwable {
        acceptToken();
        MethodInvocation invocation = invocation("bon");
        when(invocation.proceed()).thenAnswer(i -> SecurityContextHolder.getContext()
                .getAuthentication().getAuthorities().toString());
        assertEquals("[ROLE_TECHNICIEN]", jwtAdvice().invoke(invocation));
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void jetonRabbitExpireTraiteLeMessageUneFoisSansUtilisateur() throws Throwable {
        when(jwtDecoder.decode("vieux")).thenThrow(new BadJwtException("expire"));
        MethodInvocation invocation = invocation("vieux");
        when(invocation.proceed()).thenAnswer(i -> SecurityContextHolder.getContext().getAuthentication() == null);
        assertEquals(true, jwtAdvice().invoke(invocation));
        verify(invocation, times(1)).proceed();
    }

    private MethodInterceptor jwtAdvice() {
        Advice[] chain = listenerFactory.getAdviceChain();
        return (MethodInterceptor) chain[0];
    }

    private static MethodInvocation invocation(String token) {
        MessageProperties props = new MessageProperties();
        props.setHeader("Authorization", "Bearer " + token);
        MethodInvocation invocation = mock(MethodInvocation.class);
        when(invocation.getArguments()).thenReturn(new Object[]{null, new Message(new byte[0], props)});
        return invocation;
    }
}
