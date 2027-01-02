package io.github.surmani.ticketflow.common.web;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.FilterChain;
import java.io.BufferedReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.util.unit.DataSize;

class RequestSizeLimitFilterTest {

    private final RequestSizeLimitFilter filter = new RequestSizeLimitFilter(DataSize.ofBytes(100));

    @Test
    void declaredLengthOverTheLimitIsRejectedWithoutCallingTheApplication() throws Exception {
        AtomicBoolean called = new AtomicBoolean();
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request("x".repeat(101), true), response, (req, res) -> called.set(true));

        assertThat(response.getStatus()).isEqualTo(413);
        assertThat(called).isFalse();
    }

    @Test
    void chunkedBodyIsCountedWhenReadAsBytes() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request("x".repeat(500), false), response, readAll(false));

        assertThat(response.getStatus()).isEqualTo(413);
        assertThat(response.getContentAsString()).contains("Payload too large");
    }

    @Test
    void chunkedBodyIsCountedWhenReadAsText() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request("x".repeat(500), false), response, readAll(true));

        assertThat(response.getStatus()).isEqualTo(413);
    }

    @Test
    void bodyWithinTheLimitPassesUntouched() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        StringBuilder seen = new StringBuilder();

        filter.doFilter(request("{\"a\":1}", false), response, (req, res) -> {
            try (BufferedReader reader = req.getReader()) {
                seen.append(reader.readLine());
            }
        });

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(seen).hasToString("{\"a\":1}");
    }

    private static FilterChain readAll(boolean asText) {
        return (req, res) -> {
            if (asText) {
                try (BufferedReader reader = req.getReader()) {
                    while (reader.read() != -1) {
                        // read everything
                    }
                }
            } else {
                req.getInputStream().readAllBytes();
            }
        };
    }

    /** A request whose body length is either declared or unknown (as for a chunked body). */
    private static MockHttpServletRequest request(String body, boolean declareLength) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/login") {
            @Override
            public long getContentLengthLong() {
                return declareLength ? super.getContentLengthLong() : -1;
            }

            @Override
            public int getContentLength() {
                return declareLength ? super.getContentLength() : -1;
            }
        };
        request.setContent(body.getBytes(StandardCharsets.UTF_8));
        request.setCharacterEncoding("UTF-8");
        return request;
    }
}
