package io.github.surmani.ticketflow.common.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;

class TokenCheckFailureHandlerTest {

    private final TokenCheckFailureHandler handler = new TokenCheckFailureHandler();

    @Test
    void invalidTokenGets401() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.onAuthenticationFailure(
                new MockHttpServletRequest(), response, new InvalidBearerTokenException("expired"));

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getHeader("WWW-Authenticate")).contains("invalid_token");
    }

    @Test
    void unreachableKeysGet503WithRetryAfterAndNoInternals() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.onAuthenticationFailure(
                new MockHttpServletRequest(),
                response,
                new AuthenticationServiceException(
                        "I/O error on GET http://auth:8081/.well-known/jwks.json", new java.io.IOException("timeout")));

        assertThat(response.getStatus()).isEqualTo(503);
        assertThat(response.getHeader("Retry-After")).isEqualTo("5");
        assertThat(response.getContentType()).isEqualTo("application/problem+json");
        assertThat(response.getContentAsString())
                .contains("Service unavailable")
                .doesNotContain("jwks");
    }

    @Test
    void installsItselfOnTheBearerTokenFilter() {
        BearerTokenAuthenticationFilter filter =
                new BearerTokenAuthenticationFilter((AuthenticationManager) authentication -> null);

        assertThat(TokenCheckFailureHandler.install().postProcess(filter)).isSameAs(filter);
    }
}
