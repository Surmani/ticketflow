package io.github.surmani.ticketflow.common.security;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.config.ObjectPostProcessor;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;

/**
 * What a service answers when a bearer token cannot be accepted.
 *
 * <ul>
 *   <li>The token is invalid (forged, expired, wrong issuer...): {@code 401} with {@code invalid_token}, the client
 *       must log in again.
 *   <li>The token could not be checked because the auth-service's public keys are unreachable: {@code 503} with
 *       {@code Retry-After}. A {@code 401} would be wrong here: the token may be valid, and the client would throw away
 *       a good session. Spring's default is to let this error escape as a {@code 500}.
 * </ul>
 */
public final class TokenCheckFailureHandler implements AuthenticationFailureHandler {

    private static final Logger LOG = LoggerFactory.getLogger(TokenCheckFailureHandler.class);

    static final String RETRY_AFTER_SECONDS = "5";
    private static final String UNAVAILABLE = "{\"type\":\"about:blank\",\"title\":\"Service unavailable\","
            + "\"status\":503,\"detail\":\"The access token could not be checked right now."
            + " Please try again shortly.\"}";

    private final AuthenticationEntryPoint invalidToken = new BearerTokenAuthenticationEntryPoint();

    /** Use as {@code oauth2ResourceServer(rs -> rs.withObjectPostProcessor(TokenCheckFailureHandler.install()))}. */
    public static ObjectPostProcessor<BearerTokenAuthenticationFilter> install() {
        TokenCheckFailureHandler handler = new TokenCheckFailureHandler();
        return new ObjectPostProcessor<>() {
            @Override
            public <O extends BearerTokenAuthenticationFilter> O postProcess(O filter) {
                filter.setAuthenticationFailureHandler(handler);
                return filter;
            }
        };
    }

    @Override
    public void onAuthenticationFailure(
            HttpServletRequest request, HttpServletResponse response, AuthenticationException exception)
            throws IOException, ServletException {
        if (exception instanceof AuthenticationServiceException) {
            // Never log the token; the cause names the JWKS call that failed.
            LOG.warn(
                    "Access token could not be checked: {}",
                    exception.getCause() == null
                            ? exception.getClass().getSimpleName()
                            : exception.getCause().getClass().getSimpleName());
            response.setStatus(HttpStatus.SERVICE_UNAVAILABLE.value());
            response.setHeader(HttpHeaders.RETRY_AFTER, RETRY_AFTER_SECONDS);
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            response.getWriter().write(UNAVAILABLE);
            return;
        }
        invalidToken.commence(request, response, exception);
    }
}
