package io.github.surmani.ticketflow.auth.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.regex.Pattern;

/**
 * Generates and hashes opaque tokens (e-mail verification, refresh tokens).
 *
 * <p>A token is 32 random bytes from {@link SecureRandom} (256 bits), encoded as URL-safe Base64 without padding (43
 * characters). Only its SHA-256 hash is stored. A fast hash is enough here, unlike for passwords: the token has full
 * entropy, so it cannot be guessed or brute-forced from its hash.
 */
public final class OpaqueTokens {

    private static final int TOKEN_BYTES = 32;
    private static final Pattern TOKEN_FORMAT = Pattern.compile("^[A-Za-z0-9_-]{43}$");
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();

    private OpaqueTokens() {}

    /** Returns a new random token, to be sent to the user and never stored. */
    public static String generate() {
        byte[] bytes = new byte[TOKEN_BYTES];
        RANDOM.nextBytes(bytes);
        return ENCODER.encodeToString(bytes);
    }

    /** Whether the value has the format of a token, checked before touching the database. */
    public static boolean hasValidFormat(String token) {
        return token != null && TOKEN_FORMAT.matcher(token).matches();
    }

    /** SHA-256 of the token, as 64 lower-case hex characters: the value stored in the database. */
    public static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
