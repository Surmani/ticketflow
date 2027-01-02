package io.github.surmani.ticketflow.event.security;

import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.jwk.source.JWKSourceBuilder;
import com.nimbusds.jose.jwk.source.RateLimitReachedException;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jose.util.DefaultResourceRetriever;
import java.net.MalformedURLException;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/**
 * Checks access tokens with the auth-service's public keys, fetched from its JWKS endpoint.
 *
 * <ul>
 *   <li>Only RS256 is accepted, so a token signed with HMAC using the public key as the secret, or an unsigned token,
 *       is refused.
 *   <li>Expiry (with the default 60 s clock skew), issuer and audience are validated.
 *   <li>Keys are fetched on the first request, not at startup, so the event-service starts even if the auth-service is
 *       down. They are cached for 5 minutes, and fetched again when a token names an unknown key id, so a key rotation
 *       in the auth-service needs no restart.
 *   <li>Fetches are at least {@code jwks-min-refresh-interval} apart (30 s): tokens with made-up key ids are refused
 *       without calling the auth-service, so anonymous requests cannot use this service to flood it.
 *   <li>The JWKS call has short timeouts and a 64 KB size limit: a slow or misbehaving endpoint makes token checks fail
 *       fast instead of piling up.
 * </ul>
 */
@Configuration(proxyBeanMethods = false)
class JwtDecoderConfig {

    static final int JWKS_SIZE_LIMIT_BYTES = 64 * 1024;

    @Bean
    JwtDecoder jwtDecoder(JwtProperties properties) throws MalformedURLException {
        int timeoutMillis = Math.toIntExact(properties.jwksTimeout().toMillis());
        JWKSource<SecurityContext> keys = JWKSourceBuilder.<SecurityContext>create(
                        properties.jwkSetUri().toURL(),
                        new DefaultResourceRetriever(timeoutMillis, timeoutMillis, JWKS_SIZE_LIMIT_BYTES))
                .cache(true)
                .rateLimited(properties.jwksMinRefreshInterval().toMillis())
                .build();

        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSource(unknownKeyWhenRateLimited(keys))
                .jwsAlgorithm(SignatureAlgorithm.RS256)
                .build();
        OAuth2TokenValidator<Jwt> audience = new JwtClaimValidator<List<String>>(
                JwtClaimNames.AUD, aud -> aud != null && aud.contains(properties.audience()));
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(properties.issuer()), audience));
        return decoder;
    }

    /**
     * A fetch refused by the rate limit means the keys are fresh and the token's key id is not among them: the token is
     * answered as invalid (401), not as "keys unavailable" (503), which is kept for a JWKS that cannot be reached.
     */
    static JWKSource<SecurityContext> unknownKeyWhenRateLimited(JWKSource<SecurityContext> keys) {
        return (selector, context) -> {
            try {
                return keys.get(selector, context);
            } catch (RateLimitReachedException e) {
                return List.of();
            }
        };
    }
}
