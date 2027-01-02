package io.github.surmani.ticketflow.common.logging;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Masks sensitive values in log text: passwords and other secrets in {@code key=value} or JSON form, bearer tokens,
 * JWTs, payment card numbers and e-mail addresses.
 *
 * <p>The code never logs these on purpose. This is a safety net for mistakes, such as a library putting a request body
 * or a connection string in an exception message.
 */
public final class LogMasker {

    static final String REDACTED = "[REDACTED]";

    /** Logged instead of the line if masking itself ever fails: a line that cannot be masked is not logged as is. */
    static final String MASKING_FAILED = "[log line hidden: masking failed]";

    private static final Pattern JWT = Pattern.compile("\\beyJ[A-Za-z0-9_-]{5,}\\.[A-Za-z0-9_-]{5,}\\.[A-Za-z0-9_-]*");

    private static final Pattern BEARER = Pattern.compile("(?i)\\b(bearer\\s+)[A-Za-z0-9._~+/=-]+");

    private static final Pattern SECRET_FIELD = Pattern.compile(
            "(?i)(\"?\\b(?:password|newPassword|passwd|pwd|secret|clientSecret|apiKey|api[_-]key|token|accessToken"
                    + "|refreshToken|authorization|cardNumber|card[_-]number|pan|cvv|cvc)\\b\"?\\s*[:=]\\s*)"
                    // Possessive, without alternation inside the repetition: a long value cannot overflow the stack.
                    + "(\"[^\"\\\\]*+(?:\\\\.[^\"\\\\]*+)*+\"|[^\\s,;&}\\]]++)");

    /**
     * Passwords can be passphrases with spaces: an unquoted password value is masked up to the next separator or the
     * end of the line, not only up to the first space. This can mask a few extra words, which is the safe side.
     */
    private static final Pattern PASSWORD_FIELD = Pattern.compile(
            "(?i)(\\b(?:password|newPassword|passwd|pwd|secret)\\s*[:=]\\s*\\[REDACTED\\])[^,;&}\\]\\r\\n\"]++");

    private static final Pattern CARD = Pattern.compile("(?<![\\d-])(?:\\d[ -]?){12,18}\\d(?![\\d-])");

    private static final Pattern EMAIL = Pattern.compile(
            "\\b([A-Za-z0-9._%+-])[A-Za-z0-9._%+-]*@([A-Za-z0-9-]+(?:\\.[A-Za-z0-9-]+)*\\.[A-Za-z]{2,})\\b");

    private LogMasker() {}

    /** Returns the text with every sensitive value masked; {@code null} stays {@code null}. */
    public static String mask(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        try {
            return maskOrThrow(text);
        } catch (RuntimeException | StackOverflowError e) {
            return MASKING_FAILED;
        }
    }

    private static String maskOrThrow(String text) {
        String masked = JWT.matcher(text).replaceAll("[JWT]");
        masked = BEARER.matcher(masked).replaceAll("$1" + REDACTED);
        masked = SECRET_FIELD.matcher(masked).replaceAll(match -> {
            String value = match.group(2);
            String replacement = value.startsWith("\"") ? "\"" + REDACTED + "\"" : REDACTED;
            return Matcher.quoteReplacement(match.group(1) + replacement);
        });
        masked = PASSWORD_FIELD.matcher(masked).replaceAll("$1");
        masked = maskCards(masked);
        return EMAIL.matcher(masked).replaceAll("$1***@$2");
    }

    private static String maskCards(String text) {
        Matcher matcher = CARD.matcher(text);
        StringBuilder result = new StringBuilder();
        while (matcher.find()) {
            String digits = matcher.group().replaceAll("[ -]", "");
            String replacement =
                    passesLuhn(digits) ? "[CARD ****" + digits.substring(digits.length() - 4) + "]" : matcher.group();
            matcher.appendReplacement(result, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    /** Card numbers pass the Luhn check; most other long digit runs (ids, timestamps) do not. */
    static boolean passesLuhn(String digits) {
        int sum = 0;
        boolean doubleIt = false;
        for (int i = digits.length() - 1; i >= 0; i--) {
            int digit = digits.charAt(i) - '0';
            if (doubleIt) {
                digit *= 2;
                if (digit > 9) {
                    digit -= 9;
                }
            }
            sum += digit;
            doubleIt = !doubleIt;
        }
        return sum % 10 == 0;
    }
}
