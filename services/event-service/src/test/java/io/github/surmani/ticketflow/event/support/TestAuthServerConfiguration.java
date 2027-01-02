package io.github.surmani.ticketflow.event.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;

/** Runs a {@link TestAuthServer} and points the event-service's token checks at it. */
@TestConfiguration(proxyBeanMethods = false)
public class TestAuthServerConfiguration {

    @Bean(destroyMethod = "close")
    TestAuthServer testAuthServer() {
        return new TestAuthServer();
    }

    @Bean
    DynamicPropertyRegistrar jwtProperties(TestAuthServer authServer) {
        return registry -> {
            registry.add("event.jwt.jwk-set-uri", authServer::jwkSetUri);
            registry.add("event.jwt.issuer", () -> TestAuthServer.ISSUER);
            // Short, so the key rotation test does not wait 30 s; still long enough for the flooding test.
            registry.add("event.jwt.jwks-min-refresh-interval", () -> "2s");
        };
    }
}
