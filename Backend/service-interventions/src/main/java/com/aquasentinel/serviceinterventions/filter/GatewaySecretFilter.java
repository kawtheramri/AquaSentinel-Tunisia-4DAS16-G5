package com.aquasentinel.serviceinterventions.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Filtre de protection d'accès direct sur {@code service-interventions}.
 *
 * Toute requête arrivant directement sur ce microservice (hors passerelle API)
 * doit présenter le header {@code X-Gateway-Secret} avec la valeur attendue.
 * Les endpoints {@code /actuator/**} sont exclus (santé Docker, monitoring).
 *
 * Réponse en cas d'accès direct refusé : HTTP 403
 * {@code "Direct access denied. Use the API Gateway."}
 */
@Component
public class GatewaySecretFilter extends OncePerRequestFilter {

    public static final String SECRET_HEADER = "X-Gateway-Secret";
    public static final String DENIED_MESSAGE = "Direct access denied. Use the API Gateway.";

    private final String gatewaySecret;

    public GatewaySecretFilter(@Value("${gateway.secret:}") String gatewaySecret) {
        this.gatewaySecret = gatewaySecret;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path.startsWith("/actuator/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain)
            throws ServletException, IOException {

        String secret = request.getHeader(SECRET_HEADER);

        if (!isValid(secret)) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"error\":\"" + DENIED_MESSAGE + "\"}");
            return;
        }

        filterChain.doFilter(request, response);
    }

    private boolean isValid(String secret) {
        // Si le secret n'est pas configuré (vide ou absent), le filtre est désactivé : tout passe.
        if (gatewaySecret == null || gatewaySecret.isBlank()) {
            return true;
        }
        return secret != null && secret.equals(gatewaySecret);
    }
}
