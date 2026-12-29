package io.github.surmani.ticketflow.auth.jwt;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.core.io.Resource;

/**
 * JWT settings ({@code auth.jwt.*}).
 *
 * @param issuer the {@code iss} claim, also checked when validating tokens
 * @param audience the {@code aud} claim, also checked when validating tokens
 * @param accessTokenTtl how long an access token is valid
 * @param privateKeyLocation PEM file (PKCS#8) with the RSA private key; never inside the repository
 * @param ephemeralKey local development only: generate a temporary key in memory when no key file is set
 */
@ConfigurationProperties("auth.jwt")
public record JwtProperties(
        String issuer, String audience, Duration accessTokenTtl, Resource privateKeyLocation, boolean ephemeralKey) {}
