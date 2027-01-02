package io.github.surmani.ticketflow.common.logging;

import ch.qos.logback.classic.spi.ILoggingEvent;
import org.springframework.boot.logging.logback.ExtendedWhitespaceThrowableProxyConverter;

/**
 * Logback {@code %wEx}: stack traces, masked by {@link LogMasker}, since exception messages can contain values such as
 * a request body or a connection string. Registered in logback-spring.xml.
 */
public class MaskingThrowableConverter extends ExtendedWhitespaceThrowableProxyConverter {

    @Override
    public String convert(ILoggingEvent event) {
        return LogMasker.mask(super.convert(event));
    }
}
