package com.example.userservice.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Refuse tout appel qui ne vient pas de la Gateway (ou d'un autre microservice)
 * grâce au header X-Gateway-Secret.
 * Exception : /actuator/** reste accessible pour l'observabilité (captures, healthcheck Docker).
 */
@Component
public class GatewayOnlyFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Gateway-Secret";

    @Value("${gateway.security.secret:aquasentinel-gateway-2026}")
    private String expectedSecret;

    @Value("${gateway.security.enabled:true}")
    private boolean enabled;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !enabled || request.getRequestURI().startsWith("/actuator");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String provided = request.getHeader(HEADER);
        if (expectedSecret != null && !expectedSecret.isBlank() && expectedSecret.equals(provided)) {
            filterChain.doFilter(request, response);
            return;
        }

        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write("{\"error\":\"Forbidden\",\"message\":\"Direct access denied. Use the API Gateway.\"}");
    }
}
