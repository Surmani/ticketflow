package io.github.surmani.ticketflow.auth.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import io.github.surmani.ticketflow.auth.registration.RegistrationService;
import io.github.surmani.ticketflow.auth.support.AuthServiceIntegrationTest;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** Security headers, CORS, error responses, request size limit and log masking, through the whole stack. */
@AuthServiceIntegrationTest
@ExtendWith(OutputCaptureExtension.class)
class HardeningIT {

    private static final String VALID_REGISTRATION =
            "{\"email\":\"ana@example.com\",\"password\":\"violet-tram-orbit-77\"}";

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private RegistrationService registrationService;

    @Test
    void everyResponseCarriesSecurityHeaders() {
        for (MvcTestResult result : new MvcTestResult[] {
            mvc.get().uri("/actuator/health").secure(true).exchange(),
            mvc.get().uri("/api/v1/users/me").secure(true).exchange(),
            post("/api/v1/auth/login", "{}").secure(true).exchange()
        }) {
            assertThat(result)
                    .hasHeader("Strict-Transport-Security", "max-age=31536000 ; includeSubDomains")
                    .hasHeader(
                            "Content-Security-Policy",
                            "default-src 'none'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'")
                    .hasHeader("X-Content-Type-Options", "nosniff")
                    .hasHeader("X-Frame-Options", "DENY")
                    .hasHeader("Referrer-Policy", "no-referrer")
                    .hasHeader("Permissions-Policy", "camera=(), microphone=(), geolocation=(), payment=(), usb=()")
                    .hasHeader("Cross-Origin-Opener-Policy", "same-origin")
                    .hasHeader("Cross-Origin-Resource-Policy", "same-site");
        }
    }

    @Test
    void hstsIsSentOnlyOverHttps() {
        assertThat(mvc.get().uri("/actuator/health")).doesNotContainHeader("Strict-Transport-Security");
    }

    @Test
    void responsesAreNotCachedExceptThePublicKey() {
        assertThat(mvc.get().uri("/api/v1/users/me"))
                .hasHeader("Cache-Control", "no-cache, no-store, max-age=0, must-revalidate");
        assertThat(mvc.get().uri("/.well-known/jwks.json")).hasHeader("Cache-Control", "max-age=900, public");
    }

    @Test
    void corsAllowsOnlyTheConfiguredFrontend() {
        MvcTestResult allowed = preflight("http://localhost:4200");
        assertThat(allowed)
                .hasStatus(200)
                .hasHeader("Access-Control-Allow-Origin", "http://localhost:4200")
                .doesNotContainHeader("Access-Control-Allow-Credentials");
        assertThat(allowed.getResponse().getHeader("Access-Control-Allow-Headers"))
                .containsIgnoringCase("authorization")
                .containsIgnoringCase("content-type");

        assertThat(preflight("https://evil.example"))
                .hasStatus(403)
                .doesNotContainHeader("Access-Control-Allow-Origin");
        assertThat(post("/api/v1/auth/login", "{}").header("Origin", "https://evil.example"))
                .hasStatus(403);
    }

    @Test
    void unexpectedErrorsNeverExposeInternals(CapturedOutput output) {
        doThrow(new IllegalStateException("boom at jdbc:postgresql://db/auth?password=s3cr3t-db-pass&ssl=true;"
                        + " user ana@example.com"))
                .when(registrationService)
                .register(any(), any());

        MvcTestResult result = post("/api/v1/auth/register", VALID_REGISTRATION).exchange();

        assertThat(result)
                .hasStatus(500)
                .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyText()
                .doesNotContain("boom")
                .doesNotContain("jdbc")
                .doesNotContain("Exception")
                .doesNotContain("at io.github")
                .doesNotContain("s3cr3t");
        // The full error is logged for the team, with the secret and the e-mail masked.
        assertThat(output.getAll())
                .contains("IllegalStateException")
                .contains("password=[REDACTED]")
                .contains("a***@example.com")
                .doesNotContain("s3cr3t-db-pass")
                .doesNotContain("ana@example.com");
    }

    @Test
    void clientErrorsUseFixedTexts() {
        assertProblem(post("/api/v1/auth/login", "{\"email\": ").exchange(), 400);
        assertProblem(
                mvc.post()
                        .uri("/api/v1/auth/login")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("x")
                        .exchange(),
                415);
        assertProblem(mvc.get().uri("/api/v1/auth/login").exchange(), 401);
        assertThat(post("/api/v1/auth/login", "{\"email\": ").exchange())
                .bodyJson()
                .isLenientlyEqualTo(
                        "{\"title\":\"Malformed request\",\"detail\":\"The request body is not valid JSON.\"}");
    }

    @Test
    void oversizedBodiesAreRejectedBeforeParsing() {
        String big = "{\"email\":\"" + "a".repeat(20_000) + "@example.com\",\"password\":\"x\"}";

        assertThat(post("/api/v1/auth/login", big).exchange())
                .hasStatus(413)
                .bodyJson()
                .isLenientlyEqualTo("{\"title\":\"Payload too large\"}");
    }

    @Test
    void logLinesAreMaskedEvenWhenCodeLogsASecretByMistake(CapturedOutput output) {
        Logger log = LoggerFactory.getLogger("test.mistake");
        log.info("request body {\"password\":\"plain-text-oops\"} with Bearer abc.def.ghi");

        assertThat(output.getAll())
                .contains("\"password\":\"[REDACTED]\"")
                .contains("Bearer [REDACTED]")
                .doesNotContain("plain-text-oops")
                .doesNotContain("abc.def.ghi");
    }

    private void assertProblem(MvcTestResult result, int status) {
        assertThat(result).hasStatus(status);
        String body = new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
        assertThat(body).doesNotContain("Exception").doesNotContain("at org.").doesNotContain("trace");
    }

    private MvcTestResult preflight(String origin) {
        return mvc.options()
                .uri("/api/v1/auth/login")
                .header("Origin", origin)
                .header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers", "content-type,authorization")
                .exchange();
    }

    private MockMvcTester.MockMvcRequestBuilder post(String uri, String body) {
        return mvc.post().uri(uri).contentType(MediaType.APPLICATION_JSON).content(body);
    }
}
