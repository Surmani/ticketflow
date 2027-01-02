package io.github.surmani.ticketflow.event.security;

import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.web.client.RestTemplate;

/**
 * Checks access tokens with the auth-service's public keys, fetched from its JWKS endpoint.
 *
 * <ul>
 *   <li>Only RS256 is accepted, so a token signed with HMAC using the public key as the secret, or an unsigned token,
 *       is refused.
 *   <li>Expiry (with the default 60 s clock skew), issuer and audience are validated.
 *   <li>Keys are fetched on the first request, not at startup, so the event-service starts even if the auth-service is
 *       down. They are cached, and fetched again when a token names an unknown key id, so a key rotation in the
 *       auth-service needs no restart here.
 *   <li>The JWKS call has short timeouts: a slow auth-service makes token checks fail fast instead of piling up.
 * </ul>
 */
@Configuration(proxyBeanMethods = false)
class JwtDecoderConfig {

    @Bean
    JwtDecoder jwtDecoder(JwtProperties properties) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(properties.jwksTimeout());
        requestFactory.setReadTimeout(properties.jwksTimeout());
        RestTemplate jwksClient = new RestTemplate(requestFactory);

        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(
                        properties.jwkSetUri().toString())
                .jwsAlgorithm(SignatureAlgorithm.RS256)
                .restOperations(jwksClient)
                .build();
        OAuth2TokenValidator<Jwt> audience = new JwtClaimValidator<List<String>>(
                JwtClaimNames.AUD, aud -> aud != null && aud.contains(properties.audience()));
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(properties.issuer()), audience));
        return decoder;
    }
}
