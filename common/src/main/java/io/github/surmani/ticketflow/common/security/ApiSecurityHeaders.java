package io.github.surmani.ticketflow.common.security;

import java.time.Duration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.security.web.header.writers.StaticHeadersWriter;

/**
 * Strict security headers for a JSON API, the same on every service: the responses are never rendered as pages, so the
 * Content Security Policy allows nothing, framing is denied and no referrer is sent. HSTS (one year, subdomains) is
 * written on HTTPS requests.
 */
public final class ApiSecurityHeaders {

    /** JSON API: nothing may be loaded, framed or submitted from its responses. */
    public static final String CONTENT_SECURITY_POLICY =
            "default-src 'none'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'";

    public static final String PERMISSIONS_POLICY = "camera=(), microphone=(), geolocation=(), payment=(), usb=()";

    private ApiSecurityHeaders() {}

    /** Use as {@code http.headers(ApiSecurityHeaders.strict())}. */
    public static Customizer<HeadersConfigurer<HttpSecurity>> strict() {
        return withContentSecurityPolicy(CONTENT_SECURITY_POLICY);
    }

    /**
     * The same headers with another Content-Security-Policy, for the few pages a browser renders, such as API docs.
     * Keep it as strict as the page allows.
     */
    public static Customizer<HeadersConfigurer<HttpSecurity>> withContentSecurityPolicy(String policy) {
        return headers -> headers.httpStrictTransportSecurity(hsts -> hsts.includeSubDomains(true)
                        .maxAgeInSeconds(Duration.ofDays(365).toSeconds()))
                .contentSecurityPolicy(csp -> csp.policyDirectives(policy))
                .frameOptions(frame -> frame.deny())
                .referrerPolicy(referrer -> referrer.policy(ReferrerPolicy.NO_REFERRER))
                .addHeaderWriter(new StaticHeadersWriter("Permissions-Policy", PERMISSIONS_POLICY))
                .addHeaderWriter(new StaticHeadersWriter("Cross-Origin-Opener-Policy", "same-origin"))
                .addHeaderWriter(new StaticHeadersWriter("Cross-Origin-Resource-Policy", "same-site"));
    }
}
