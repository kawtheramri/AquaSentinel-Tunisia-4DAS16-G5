package service;

import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.client.RestClient;

@Configuration
public class IntegrationClientsConfig {

    /** Propage Authorization: Bearer sur tous les appels RestClient (y compris les listeners). */
    @Bean
    ClientHttpRequestInterceptor jwtRestClientInterceptor() {
        return (request, body, execution) -> {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication instanceof JwtAuthenticationToken jwtAuth) {
                request.getHeaders().set(HttpHeaders.AUTHORIZATION,
                        "Bearer " + jwtAuth.getToken().getTokenValue());
            }
            return execution.execute(request, body);
        };
    }

    @Bean @LoadBalanced
    RestClient.Builder loadBalancedRestClientBuilder(ClientHttpRequestInterceptor jwtRestClientInterceptor) {
        return RestClient.builder().requestInterceptor(jwtRestClientInterceptor);
    }
}
