package io.github.surmani.ticketflow.common.security;

import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;

/** The {@code roles} claim of TicketFlow access tokens, issued by the auth-service and read by every service. */
public final class JwtRoles {

    /** Claim holding the user's roles, such as {@code ["CUSTOMER", "ADMIN"]}. */
    public static final String CLAIM = "roles";

    private JwtRoles() {}

    /** Maps the {@code roles} claim to Spring Security authorities ({@code ROLE_CUSTOMER}, ...). */
    public static JwtAuthenticationConverter authenticationConverter() {
        JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName(CLAIM);
        authorities.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authorities);
        return converter;
    }
}
