package io.github.surmani.ticketflow.auth.security;

import io.github.surmani.ticketflow.common.security.ApiCors;
import io.github.surmani.ticketflow.common.security.ApiSecurityHeaders;
import io.github.surmani.ticketflow.common.security.JwtRoles;
import java.util.List;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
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
 * HTTP security rules. Everything requires a valid access token by default; only the endpoints listed here are public.
 *
 * <p>The API is stateless and does not use cookies or server sessions: clients send the access token as
 * {@code Authorization: Bearer <token>}, which browsers never attach automatically. CSRF attacks rely on credentials
 * sent automatically (cookies), so CSRF protection, form login, HTTP Basic and logout are disabled.
 *
 * <p>Roles come from the token's {@code roles} claim as {@code ROLE_*} authorities and are checked with
 * {@code @PreAuthorize} (for example on the admin endpoints and services).
 *
 * <p>Every response carries strict security headers: the API only returns JSON, so the Content Security Policy allows
 * nothing at all. Browsers may call the API only from the origins in {@code auth.cors.allowed-origins}.
 */
@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
@EnableConfigurationProperties(CorsProperties.class)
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
                                HttpMethod.POST,
                                "/api/v1/auth/register",
                                "/api/v1/auth/login",
                                "/api/v1/auth/refresh",
                                "/api/v1/auth/logout",
                                "/api/v1/auth/verify-email",
                                "/api/v1/auth/verify-email/resend",
                                "/api/v1/auth/password/forgot",
                                "/api/v1/auth/password/reset")
                        .permitAll()
                        .requestMatchers(
                                HttpMethod.GET,
                                "/.well-known/jwks.json",
                                "/actuator/health",
                                "/actuator/health/**",
                                "/actuator/info")
                        .permitAll()
                        .requestMatchers("/error")
                        .permitAll()
                        .anyRequest()
                        .authenticated())
                .oauth2ResourceServer(resourceServer ->
                        resourceServer.jwt(jwt -> jwt.jwtAuthenticationConverter(JwtRoles.authenticationConverter())))
                .build();
    }

    /** CORS for the frontend (see {@link ApiCors}). */
    @Bean
    CorsConfigurationSource corsConfigurationSource(CorsProperties properties) {
        return ApiCors.source(properties.allowedOrigins(), List.of("GET", "POST", "PUT", "DELETE"));
    }
}
