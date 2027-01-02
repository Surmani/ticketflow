package io.github.surmani.ticketflow.event.security;

import io.github.surmani.ticketflow.common.security.ApiCors;
import io.github.surmani.ticketflow.common.security.ApiSecurityHeaders;
import io.github.surmani.ticketflow.common.security.JwtRoles;
import io.github.surmani.ticketflow.common.security.TokenCheckFailureHandler;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfigurationSource;

/**
 * HTTP security rules of the event-service.
 *
 * <ul>
 *   <li><b>Public:</b> reading the catalog ({@code GET /api/v1/events/**}) and health checks, with or without a token.
 *   <li><b>Admins only:</b> everything under {@code /api/v1/admin/**}, checked here by URL and again with
 *       {@code @PreAuthorize} on the controllers (defense in depth).
 *   <li><b>Anything else:</b> a valid access token. New endpoints are therefore protected by default.
 * </ul>
 *
 * The service never issues tokens: it only validates the auth-service's (see {@link JwtDecoderConfig}). Stateless, no
 * cookies, so CSRF protection, sessions, form login and HTTP Basic are off. Strict headers and CORS are shared with the
 * other services.
 */
@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http.csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> {})
                .headers(ApiSecurityHeaders.strict())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(auth -> auth.requestMatchers(
                                HttpMethod.GET, "/api/v1/events", "/api/v1/events/**")
                        .permitAll()
                        .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**", "/actuator/info")
                        .permitAll()
                        .requestMatchers("/error")
                        .permitAll()
                        .requestMatchers("/api/v1/admin/**")
                        .hasRole("ADMIN")
                        .anyRequest()
                        .authenticated())
                .oauth2ResourceServer(resourceServer -> resourceServer
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(JwtRoles.authenticationConverter()))
                        // 503 instead of 500 when the auth-service's keys cannot be fetched
                        .withObjectPostProcessor(TokenCheckFailureHandler.install()))
                .build();
    }

    /** CORS for the frontend (see {@link ApiCors}). */
    @Bean
    CorsConfigurationSource corsConfigurationSource(CorsProperties properties) {
        return ApiCors.source(properties.allowedOrigins(), List.of("GET", "POST", "PUT", "DELETE"));
    }
}
