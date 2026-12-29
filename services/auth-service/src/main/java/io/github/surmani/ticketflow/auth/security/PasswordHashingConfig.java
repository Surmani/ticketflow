package io.github.surmani.ticketflow.auth.security;

import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Password hashing with Argon2id.
 *
 * <p>Parameters follow the OWASP Password Storage Cheat Sheet minimum for Argon2id: 19 MiB of memory, 2 iterations and
 * a parallelism of 1, with a 16-byte random salt and a 32-byte hash.
 *
 * <p>The encoder is a {@link DelegatingPasswordEncoder}: every hash is stored with an <code>{argon2id}</code> prefix.
 * To change the algorithm or its parameters later, register the new encoder under a new id and make it the default;
 * existing hashes keep working and can be upgraded on the next successful login.
 */
@Configuration(proxyBeanMethods = false)
public class PasswordHashingConfig {

    /** Id of the current encoder, stored as the prefix of every hash. */
    public static final String CURRENT_ENCODER_ID = "argon2id";

    static final int SALT_LENGTH_BYTES = 16;
    static final int HASH_LENGTH_BYTES = 32;
    static final int PARALLELISM = 1;
    static final int MEMORY_KIB = 19 * 1024;
    static final int ITERATIONS = 2;

    @Bean
    PasswordEncoder passwordEncoder() {
        Map<String, PasswordEncoder> encoders = Map.of(
                CURRENT_ENCODER_ID,
                new Argon2PasswordEncoder(SALT_LENGTH_BYTES, HASH_LENGTH_BYTES, PARALLELISM, MEMORY_KIB, ITERATIONS));
        return new DelegatingPasswordEncoder(CURRENT_ENCODER_ID, encoders);
    }
}
