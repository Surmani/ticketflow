package io.github.surmani.ticketflow.auth.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;

/** Starts Mailpit, the same image as docker-compose.yml, so integration tests can read the e-mails really sent. */
@TestConfiguration(proxyBeanMethods = false)
public class MailpitTestcontainer {

    static final int SMTP_PORT = 1025;
    static final int API_PORT = 8025;

    @Bean
    GenericContainer<?> mailpit() {
        return new GenericContainer<>("axllent/mailpit:v1.35.1")
                .withExposedPorts(SMTP_PORT, API_PORT)
                .waitingFor(Wait.forHttp("/readyz").forPort(API_PORT));
    }

    @Bean
    DynamicPropertyRegistrar mailpitProperties(GenericContainer<?> mailpit) {
        return registry -> {
            registry.add("spring.mail.host", mailpit::getHost);
            registry.add("spring.mail.port", () -> mailpit.getMappedPort(SMTP_PORT));
        };
    }

    @Bean
    Mailpit mailpitClient(GenericContainer<?> mailpit) {
        return new Mailpit(mailpit);
    }
}
