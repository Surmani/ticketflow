package io.github.surmani.ticketflow.auth.support;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;

/** Starts the whole service with MockMvc against a real PostgreSQL and a real SMTP server (Mailpit). */
@Documented
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
// Tests use a temporary in-memory signing key: no key file is ever needed or committed.
@SpringBootTest(properties = "auth.jwt.ephemeral-key=true")
@AutoConfigureMockMvc
@Import({PostgresTestcontainer.class, MailpitTestcontainer.class})
public @interface AuthServiceIntegrationTest {}
