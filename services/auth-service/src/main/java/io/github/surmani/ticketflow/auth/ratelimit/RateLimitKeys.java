package io.github.surmani.ticketflow.auth.ratelimit;

import io.github.surmani.ticketflow.auth.user.User;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;

/**
 * Builds the Redis keys of rate limits. E-mails and IP addresses are hashed, so Redis never holds them in plain text.
 */
final class RateLimitKeys {

    private RateLimitKeys() {}

    /** Key for a client IP. An IPv6 address counts as its /64 network, since one client usually owns a whole /64. */
    static String forIp(String remoteAddress) {
        return hash("ip:" + network(remoteAddress));
    }

    /** Key for an e-mail, case-insensitive. Works the same whether or not an account exists for it. */
    static String forAccount(String email) {
        String normalized;
        try {
            normalized = User.normalizeEmail(email);
        } catch (RuntimeException invalid) {
            normalized = String.valueOf(email);
        }
        return hash("account:" + normalized);
    }

    static String network(String remoteAddress) {
        if (remoteAddress == null || remoteAddress.isBlank()) {
            return "unknown";
        }
        // The servlet remote address is numeric. Only strings with ':' are parsed: Java reads them as IPv6 literals
        // and never makes a DNS lookup for them.
        if (!remoteAddress.contains(":")) {
            return remoteAddress;
        }
        try {
            InetAddress address = InetAddress.getByName(remoteAddress);
            if (address instanceof Inet6Address) {
                byte[] bytes = address.getAddress();
                Arrays.fill(bytes, 8, 16, (byte) 0);
                return InetAddress.getByAddress(bytes).getHostAddress() + "/64";
            }
            return address.getHostAddress();
        } catch (UnknownHostException e) {
            return remoteAddress;
        }
    }

    private static String hash(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
