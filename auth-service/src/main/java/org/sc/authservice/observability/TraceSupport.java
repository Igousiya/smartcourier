package org.sc.authservice.observability;

import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * Resolves the current Micrometer trace id for structured logs (pairs with {@code logging.pattern.*} MDC).
 */
@Component
@RequiredArgsConstructor
public class TraceSupport {

    private final ObjectProvider<Tracer> tracerProvider;

    public String currentTraceId() {
        Tracer tracer = tracerProvider.getIfAvailable();
        if (tracer == null) {
            return "n/a";
        }
        Span span = tracer.currentSpan();
        if (span == null) {
            return "n/a";
        }
        String id = span.context().traceId();
        return (id != null && !id.isEmpty()) ? id : "n/a";
    }
}
