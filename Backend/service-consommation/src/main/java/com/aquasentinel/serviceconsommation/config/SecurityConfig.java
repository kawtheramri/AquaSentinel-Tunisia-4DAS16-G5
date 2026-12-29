package com.aquasentinel.serviceconsommation.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.TaskDecorator;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Resource Server OAuth2/JWT (Keycloak) avec validation explicite du claim "iss"
 * et conversion des rï؟½les Keycloak en autoritï؟½s Spring (ROLE_*).
 * Phase de transition : les appels inter-services portant X-Gateway-Secret restent
 * acceptï؟½s en tant que principal interne (ROLE_INTERNAL_SERVICE).
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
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
                                "/swagger-ui.html", "/graphiql/**").permitAll()
                        // ecriture reservee au gestionnaire et a l admin, lecture pour tout utilisateur connecte
                        .requestMatchers(org.springframework.http.HttpMethod.GET, "/api/**").authenticated()
                        .requestMatchers("/api/measurements/**", "/api/summaries/**").hasAnyRole("ADMIN", "GESTIONNAIRE")
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(jwt ->
                        jwt.jwtAuthenticationConverter(jwtAuthConverter())))
                .addFilterBefore(internalServiceAuthFilter(), BearerTokenAuthenticationFilter.class)
                .build();
    }

    /** Transition : accepte les appels techniques sans JWT utilisateur. */
    @Bean
    OncePerRequestFilter internalServiceAuthFilter() {
        return new OncePerRequestFilter() {
            @Override
            protected boolean shouldNotFilter(HttpServletRequest request) {
                String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
                return authorization != null && authorization.startsWith("Bearer ");
            }

            @Override
            protected void doFilterInternal(HttpServletRequest request,
                                            HttpServletResponse response,
                                            FilterChain filterChain) throws ServletException, IOException {
                if (gatewaySecret != null && !gatewaySecret.isBlank()
                        && gatewaySecret.equals(request.getHeader("X-Gateway-Secret"))) {
                    SecurityContextHolder.getContext().setAuthentication(
                            new UsernamePasswordAuthenticationToken("internal-service", null,
                                    List.of(new SimpleGrantedAuthority("ROLE_INTERNAL_SERVICE"))));
                }
                filterChain.doFilter(request, response);
            }
        };
    }

    /** JWKS interne (Docker) + validation stricte du claim iss. */
    @Bean
    JwtDecoder jwtDecoder() {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(jwkSetUri).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(jwtIssuer));
        return decoder;
    }

    /** realm_access.roles (et roles plat) -> ROLE_... attendu par Spring Security. */
    @Bean
    JwtAuthenticationConverter jwtAuthConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwt -> toAuthorities(jwt));
        return converter;
    }

    static Collection<org.springframework.security.core.GrantedAuthority> toAuthorities(Jwt jwt) {
        Set<String> names = new LinkedHashSet<>();
        Object realmAccess = jwt.getClaim("realm_access");
        if (realmAccess instanceof Map<?, ?> map && map.get("roles") instanceof List<?> list) {
            list.forEach(role -> { if (role != null) names.add(role.toString()); });
        }
        Object flatRoles = jwt.getClaim("roles");
        if (flatRoles instanceof List<?> list) {
            list.forEach(role -> { if (role != null) names.add(role.toString()); });
        }
        return names.stream()
                .map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                .collect(Collectors.toList());
    }

    /** Propage le SecurityContext (JWT) aux threads @Async / @Scheduled / listeners. */
    @Bean
    TaskDecorator taskDecorator() {
        return runnable -> {
            SecurityContext captured = SecurityContextHolder.createEmptyContext();
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication != null) {
                captured.setAuthentication(authentication);
            }
            return () -> {
                SecurityContext previous = SecurityContextHolder.getContext();
                try {
                    SecurityContextHolder.setContext(captured);
                    runnable.run();
                } finally {
                    SecurityContextHolder.setContext(previous);
                }
            };
        };
    }
}