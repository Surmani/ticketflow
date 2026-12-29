package io.github.surmani.ticketflow.auth.security;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.zip.GZIPInputStream;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * Password rules, following NIST SP 800-63B: a minimum length and a check against known common or breached passwords,
 * without composition rules (such as "one symbol") that push users towards predictable passwords.
 */
@Component
public class PasswordPolicy {

    /** Minimum number of characters. */
    public static final int MIN_LENGTH = 12;

    /** Maximum number of characters, high enough for passphrases while bounding the hashing work. */
    public static final int MAX_LENGTH = 128;

    static final String TOO_SHORT = "must have at least " + MIN_LENGTH + " characters";
    static final String TOO_LONG = "must have at most " + MAX_LENGTH + " characters";
    static final String TOO_COMMON = "is too common or has appeared in a data breach";

    private static final String COMMON_PASSWORDS = "security/common-passwords.txt.gz";

    private final Set<String> commonPasswords;

    public PasswordPolicy() {
        this.commonPasswords = loadCommonPasswords();
    }

    /**
     * Checks a password against the policy.
     *
     * @return the reason the password is rejected, or empty if it is acceptable
     */
    public Optional<String> violation(String password) {
        if (password == null) {
            return Optional.of(TOO_SHORT);
        }
        int length = password.codePointCount(0, password.length());
        if (length < MIN_LENGTH) {
            return Optional.of(TOO_SHORT);
        }
        if (length > MAX_LENGTH) {
            return Optional.of(TOO_LONG);
        }
        if (commonPasswords.contains(password.toLowerCase(Locale.ROOT))) {
            return Optional.of(TOO_COMMON);
        }
        return Optional.empty();
    }

    /** Number of common passwords loaded. */
    int commonPasswordCount() {
        return commonPasswords.size();
    }

    private static Set<String> loadCommonPasswords() {
        try (InputStream in = new ClassPathResource(COMMON_PASSWORDS).getInputStream();
                BufferedReader reader =
                        new BufferedReader(new InputStreamReader(new GZIPInputStream(in), StandardCharsets.UTF_8))) {
            Set<String> passwords = new HashSet<>();
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.isEmpty()) {
                    passwords.add(line);
                }
            }
            return Set.copyOf(passwords);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not load the common passwords list", e);
        }
    }
}
