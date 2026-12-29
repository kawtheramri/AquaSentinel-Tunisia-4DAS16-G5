package com.aquasentinel.gateway.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.ReactiveOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.oauth2.server.resource.authentication.ReactiveJwtAuthenticationConverterAdapter;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsConfigurationSource;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;
import reactor.core.publisher.Mono;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Resource Server OAuth2/JWT (Keycloak) cote Gateway WebFlux.
 * Valide la signature JWKS et le claim "iss", convertit realm_access.roles en
 * ROLE_*, applique la matrice des roles et relaie le token (TokenRelay).
 */
@Configuration
@EnableWebFluxSecurity
public class SecurityConfig {

    @Value("${security.jwt.issuer:http://localhost:8180/realms/aquasentinel}")
    private String jwtIssuer;

    @Value("${security.jwt.jwk-set-uri:http://localhost:8180/realms/aquasentinel/protocol/openid-connect/certs}")
    private String jwkSetUri;

    @Bean
    SecurityWebFilterChain springSecurityFilterChain(ServerHttpSecurity http) {
        return http
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .cors(Customizer.withDefaults())
                .authorizeExchange(ex -> ex
                        .pathMatchers("/actuator/health", "/actuator/info", "/actuator/metrics", "/actuator/metrics/**",
                                // Swagger : seule la description de l'API est publique
                                "/docs/*/v3/api-docs", "/docs/*/v3/api-docs/**",
                                "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**",
                                "/graphiql/**", "/fallback/**").permitAll()
                        // Le reste de /docs est interdit : sinon on contourne les roles
                        .pathMatchers("/docs/**").denyAll()
                        // Fuites : seul ADMIN peut supprimer (403 pour les autres roles)
                        .pathMatchers(HttpMethod.DELETE, "/api/leaks/**", "/api/rules/**").hasRole("ADMIN")
                        // Fuites : USER peut lire, mais pas creer ni modifier
                        .pathMatchers(HttpMethod.POST, "/api/leaks/**").hasAnyRole("ADMIN", "GESTIONNAIRE", "TECHNICIEN")
                        .pathMatchers(HttpMethod.PUT, "/api/leaks/**").hasAnyRole("ADMIN", "GESTIONNAIRE", "TECHNICIEN")
                        .pathMatchers(HttpMethod.PATCH, "/api/leaks/**").hasAnyRole("ADMIN", "GESTIONNAIRE", "TECHNICIEN")
                        // Regles : seul ADMIN peut creer ou modifier
                        .pathMatchers(HttpMethod.POST, "/api/rules/**").hasRole("ADMIN")
                        .pathMatchers(HttpMethod.PUT, "/api/rules/**").hasRole("ADMIN")
                        .pathMatchers(HttpMethod.PATCH, "/api/rules/**").hasRole("ADMIN")
                        .pathMatchers("/api/users/**", "/api/roles/**").hasRole("ADMIN")
                        .pathMatchers("/api/maintenance-requests/**", "/api/parts/**",
                                "/api/categories/**", "/api/reservations/**", "/api/suppliers/**")
                        .hasAnyRole("ADMIN", "TECHNICIEN")
                        .pathMatchers("/api/invoices/**", "/api/tariff-plans/**", "/api/billing/**")
                        .hasAnyRole("ADMIN", "AGENT_FACTURATION")
                        .anyExchange().authenticated())
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(jwt ->
                        jwt.jwtAuthenticationConverter(jwtAuthConverter())))
                .build();
    }

    @Bean
    ReactiveJwtDecoder jwtDecoder() {
        NimbusReactiveJwtDecoder decoder = NimbusReactiveJwtDecoder.withJwkSetUri(jwkSetUri).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(jwtIssuer));
        return decoder;
    }

    /**
     * TokenRelay pour Resource Server : expose le JWT Keycloak present dans le
     * SecurityContext (JwtAuthenticationToken) au GatewayFilterFactory TokenRelay,
     * sans configurer de flux OAuth2 client (le gateway valide deja le token).
     */
    @Bean
    ReactiveOAuth2AuthorizedClientManager reactiveOAuth2AuthorizedClientManager() {
        return request -> ReactiveSecurityContextHolder.getContext()
                .map(ctx -> ctx.getAuthentication())
                .filter(JwtAuthenticationToken.class::isInstance)
                .map(JwtAuthenticationToken.class::cast)
                .map(auth -> {
                    Jwt jwt = auth.getToken();
                    OAuth2AccessToken token = new OAuth2AccessToken(
                            OAuth2AccessToken.TokenType.BEARER,
                            jwt.getTokenValue(), jwt.getIssuedAt(), jwt.getExpiresAt());
                    ClientRegistration registration = ClientRegistration
                            .withRegistrationId(request.getClientRegistrationId())
                            .clientId(request.getClientRegistrationId())
                            .authorizationGrantType(AuthorizationGrantType.CLIENT_CREDENTIALS)
                            .tokenUri(jwtIssuer + "/protocol/openid-connect/token")
                            .build();
                    String principal = org.springframework.util.StringUtils.hasText(auth.getName())
                            ? auth.getName() : request.getClientRegistrationId();
                    return new OAuth2AuthorizedClient(registration, principal, token);
                });
    }

    @Bean
    Converter<Jwt, Mono<AbstractAuthenticationToken>> jwtAuthConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(SecurityConfig::toAuthorities);
        return new ReactiveJwtAuthenticationConverterAdapter(converter);
    }

    private static Collection<org.springframework.security.core.GrantedAuthority> toAuthorities(Jwt jwt) {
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

    @Bean
    CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOrigins(List.of("http://localhost:4200", "http://localhost:4300", "http://localhost:8080", "http://localhost:8099"));
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        cors.setAllowedHeaders(List.of(HttpHeaders.AUTHORIZATION, HttpHeaders.CONTENT_TYPE, "X-Gateway-Secret"));
        cors.setAllowCredentials(false);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cors);
        return source;
    }
}
