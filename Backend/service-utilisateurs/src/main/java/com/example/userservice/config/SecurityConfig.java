package com.example.userservice.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Resource Server OAuth2/JWT (Keycloak) : signature JWKS, claim "iss" et rôles ROLE_*.
 * Le rôle ADMIN sur /api/users est contrôlé par la Gateway : les autres microservices
 * appellent aussi ce service avec le jeton d'un technicien.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Value("${gateway.security.secret:aquasentinel-gateway-2026}")
    private String gatewaySecret;

    @Value("${security.jwt.issuer:http://localhost:8180/realms/aquasentinel}")
    private String jwtIssuer;

    @Value("${security.jwt.jwk-set-uri:http://localhost:8180/realms/aquasentinel/protocol/openid-connect/certs}")
    private String jwkSetUri;

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
                .csrf(csrf -> csrf.disable())
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/**", "/v3/api-docs/**", "/swagger-ui/**",
                                "/swagger-ui.html").permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(jwt ->
                        jwt.jwtAuthenticationConverter(jwtAuthConverter())))
                .addFilterBefore(new InternalServiceAuthFilter(gatewaySecret), BearerTokenAuthenticationFilter.class)
                .build();
    }

    /** JWKS interne (Docker) + validation stricte du claim iss. */
    @Bean
    JwtDecoder jwtDecoder() {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(jwkSetUri).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(jwtIssuer));
        return decoder;
    }

    /** realm_access.roles (et roles à plat) -> ROLE_... attendu par Spring Security. */
    @Bean
    JwtAuthenticationConverter jwtAuthConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(SecurityConfig::toAuthorities);
        return converter;
    }

    private static Collection<GrantedAuthority> toAuthorities(Jwt jwt) {
        Set<String> names = new LinkedHashSet<>();
        if (jwt.getClaim("realm_access") instanceof Map<?, ?> realmAccess) {
            addRoles(names, realmAccess.get("roles"));
        }
        addRoles(names, jwt.getClaim("roles"));
        return names.stream()
                .map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                .collect(Collectors.toList());
    }

    private static void addRoles(Set<String> names, Object roles) {
        if (roles instanceof List<?> list) {
            list.forEach(role -> { if (role != null) names.add(role.toString()); });
        }
    }

    /**
     * Transition : accepte les appels internes SANS jeton qui portent le bon X-Gateway-Secret.
     * Si un jeton est présent, il est toujours vérifié : un jeton falsifié donne 401, même avec le secret.
     * Ce n'est pas un bean, pour que le filtre ne s'exécute que dans la chaîne Spring Security.
     */
    private static final class InternalServiceAuthFilter extends OncePerRequestFilter {

        private final String secret;

        private InternalServiceAuthFilter(String secret) {
            this.secret = secret;
        }

        @Override
        protected boolean shouldNotFilter(HttpServletRequest request) {
            return request.getHeader(HttpHeaders.AUTHORIZATION) != null;
        }

        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                        FilterChain filterChain) throws ServletException, IOException {
            if (secret != null && !secret.isBlank()
                    && secret.equals(request.getHeader(GatewayOnlyFilter.HEADER))) {
                SecurityContext context = SecurityContextHolder.createEmptyContext();
                context.setAuthentication(new UsernamePasswordAuthenticationToken("internal-service", null,
                        List.of(new SimpleGrantedAuthority("ROLE_INTERNAL_SERVICE"))));
                SecurityContextHolder.setContext(context);
            }
            filterChain.doFilter(request, response);
        }
    }
}
