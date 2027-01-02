package io.github.surmani.ticketflow.auth.web;

import io.github.surmani.ticketflow.common.web.RequestSizeLimitFilter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.unit.DataSize;

/** Web-level protections of the auth-service. */
@Configuration(proxyBeanMethods = false)
class WebConfig {

    /** Bodies over {@code auth.http.max-request-body} get 413 before they are parsed. */
    @Bean
    RequestSizeLimitFilter requestSizeLimitFilter(@Value("${auth.http.max-request-body}") DataSize maxRequestBody) {
        return new RequestSizeLimitFilter(maxRequestBody);
    }
}
