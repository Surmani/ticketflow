package io.github.surmani.ticketflow.auth.jwt;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigInteger;
import java.security.KeyFactory;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.InvalidKeySpecException;
import java.security.spec.RSAPublicKeySpec;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.io.Resource;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/**
 * The RS256 signing key and the JWT encoder and decoder.
 *
 * <p>Only the private key is configured; the public key is derived from it. The key id ({@code kid}) is the RFC 7638
 * thumbprint of the public key, so it changes automatically when the key is rotated. The private key is never logged or
 * exposed: the JWKS endpoint publishes only the public part.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(JwtProperties.class)
public class JwtKeyConfig {

    /** Minimum RSA key size accepted for signing. */
    static final int MIN_KEY_BITS = 2048;

    private static final Logger LOG = LoggerFactory.getLogger(JwtKeyConfig.class);

    /** Spring profiles in which a temporary in-memory key is never allowed. */
    public static final String[] PRODUCTION_PROFILES = {"prod", "production"};

    @Bean
    RSAKey jwtSigningKey(JwtProperties properties, Environment environment) {
        if (properties.ephemeralKey() && environment.matchesProfiles(PRODUCTION_PROFILES)) {
            throw new IllegalStateException(
                    "AUTH_JWT_EPHEMERAL_KEY is for local development only and cannot be used in production");
        }
        return jwtSigningKey(properties);
    }

    /** Builds the signing key from the configuration, without the production check (used directly by tests). */
    RSAKey jwtSigningKey(JwtProperties properties) {
        RSAPrivateCrtKey privateKey = loadOrGenerate(properties);
        if (privateKey.getModulus().bitLength() < MIN_KEY_BITS) {
            throw new IllegalStateException("The JWT signing key must have at least " + MIN_KEY_BITS + " bits");
        }
        RSAPublicKey publicKey = publicKeyOf(privateKey);
        try {
            RSAKey withoutId = new RSAKey.Builder(publicKey).build();
            return new RSAKey.Builder(publicKey)
                    .privateKey(privateKey)
                    .keyUse(KeyUse.SIGNATURE)
                    .algorithm(JWSAlgorithm.RS256)
                    .keyID(withoutId.computeThumbprint().toString())
                    .build();
        } catch (JOSEException e) {
            throw new IllegalStateException("Could not compute the JWT key id", e);
        }
    }

    @Bean
    JwtEncoder jwtEncoder(RSAKey jwtSigningKey) {
        return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(jwtSigningKey)));
    }

    /** Validates signature, expiry, issuer and audience of incoming bearer tokens. */
    @Bean
    JwtDecoder jwtDecoder(RSAKey jwtSigningKey, JwtProperties properties) throws JOSEException {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(jwtSigningKey.toRSAPublicKey())
                .signatureAlgorithm(org.springframework.security.oauth2.jose.jws.SignatureAlgorithm.RS256)
                .build();
        OAuth2TokenValidator<Jwt> audience = new JwtClaimValidator<List<String>>(
                JwtClaimNames.AUD, aud -> aud != null && aud.contains(properties.audience()));
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(properties.issuer()), audience));
        return decoder;
    }

    private static RSAPrivateCrtKey loadOrGenerate(JwtProperties properties) {
        Resource location = properties.privateKeyLocation();
        if (location != null && location.exists()) {
            try (InputStream in = location.getInputStream()) {
                RSAPrivateKey key = RsaKeyConverters.pkcs8().convert(in);
                if (!(key instanceof RSAPrivateCrtKey crtKey)) {
                    throw new IllegalStateException("The JWT signing key must be a complete RSA private key (PKCS#8)");
                }
                LOG.info("JWT signing key loaded from the configured location");
                return crtKey;
            } catch (IOException | IllegalArgumentException e) {
                // The message never includes the key content.
                throw new IllegalStateException("Could not read the JWT signing key (PKCS#8 PEM expected)", e);
            }
        }
        if (location != null) {
            throw new IllegalStateException("JWT signing key not found at auth.jwt.private-key-location");
        }
        if (!properties.ephemeralKey()) {
            throw new IllegalStateException("No JWT signing key: set AUTH_JWT_PRIVATE_KEY_LOCATION (see the README),"
                    + " or AUTH_JWT_EPHEMERAL_KEY=true for local development only");
        }
        LOG.warn("Using a temporary JWT signing key generated in memory: for local development only."
                + " Tokens stop working when the service restarts.");
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(3072);
            return (RSAPrivateCrtKey) generator.generateKeyPair().getPrivate();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("RSA is not available", e);
        }
    }

    private static RSAPublicKey publicKeyOf(RSAPrivateCrtKey privateKey) {
        try {
            BigInteger modulus = privateKey.getModulus();
            return (RSAPublicKey) KeyFactory.getInstance("RSA")
                    .generatePublic(new RSAPublicKeySpec(modulus, privateKey.getPublicExponent()));
        } catch (NoSuchAlgorithmException | InvalidKeySpecException e) {
            throw new IllegalStateException("Could not derive the JWT public key", e);
        }
    }
}
