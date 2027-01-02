package io.github.surmani.ticketflow.event.config;

import io.github.surmani.ticketflow.common.web.RequestSizeLimitFilter;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.unit.DataSize;

/** Shared beans: a UTC clock (replaceable in tests) and the request body size limit. */
@Configuration(proxyBeanMethods = false)
public class AppConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    /** Bodies over {@code event.http.max-request-body} get 413 before they are parsed. */
    @Bean
    RequestSizeLimitFilter requestSizeLimitFilter(@Value("${event.http.max-request-body}") DataSize maxRequestBody) {
        return new RequestSizeLimitFilter(maxRequestBody);
    }
}
