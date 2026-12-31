package io.github.surmani.ticketflow.auth.audit;

import io.github.surmani.ticketflow.auth.jwt.JwtKeyConfig;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Locale;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Pseudonymizes e-mail addresses for the audit log with HMAC-SHA-256 and a server-side secret key.
 *
 * <p>A plain hash would not protect an e-mail: addresses are easy to guess, so anyone with a database dump could hash a
 * list of candidates and find out who tried to log in. Without the key ({@code AUTH_AUDIT_EMAIL_HASH_KEY}, kept outside
 * the repository and the database) the values cannot be checked. The key is required in production; elsewhere a
 * temporary key is generated at startup, so searching by e-mail only finds events since the last restart.
 */
@Component
public class EmailHasher {

    private static final Logger LOG = LoggerFactory.getLogger(EmailHasher.class);
    private static final String ALGORITHM = "HmacSHA256";
    static final int MIN_KEY_BYTES = 32;

    private final SecretKeySpec key;

    EmailHasher(@Value("${auth.audit.email-hash-key:}") String configuredKey, Environment environment) {
        this.key = new SecretKeySpec(keyBytes(configuredKey, environment), ALGORITHM);
    }

    /** For tests: a hasher with the given key. */
    static EmailHasher withKey(String key) {
        return new EmailHasher(key, null);
    }

    private static byte[] keyBytes(String configuredKey, Environment environment) {
        if (configuredKey != null && !configuredKey.isBlank()) {
            byte[] bytes = configuredKey.getBytes(StandardCharsets.UTF_8);
            if (bytes.length < MIN_KEY_BYTES) {
                throw new IllegalStateException(
                        "AUTH_AUDIT_EMAIL_HASH_KEY must have at least " + MIN_KEY_BYTES + " bytes");
            }
            return bytes;
        }
        if (environment != null && environment.matchesProfiles(JwtKeyConfig.PRODUCTION_PROFILES)) {
            throw new IllegalStateException("AUTH_AUDIT_EMAIL_HASH_KEY is required in production");
        }
        LOG.warn("AUTH_AUDIT_EMAIL_HASH_KEY is not set: using a temporary key (local development only). "
                + "Audit searches by e-mail only find events since this start.");
        byte[] random = new byte[MIN_KEY_BYTES];
        new SecureRandom().nextBytes(random);
        return random;
    }

    /** HMAC of the normalized e-mail (trimmed, lower case), as 64 hex characters. */
    public String hash(String email) {
        String normalized = email == null ? "" : email.strip().toLowerCase(Locale.ROOT);
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            return HexFormat.of().formatHex(mac.doFinal(normalized.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA-256 is not available", e);
        }
    }
}
