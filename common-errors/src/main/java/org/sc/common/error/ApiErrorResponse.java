package org.sc.common.error;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import lombok.Builder;

import java.util.List;

/**
 * Standard JSON body for REST error responses across services.
 * <p>Field order in JSON: {@code timestamp}, {@code status}, {@code code}, {@code message}, {@code traceId}, {@code details}.
 */
@Builder
@JsonPropertyOrder({"timestamp", "status", "code", "message", "traceId", "details"})
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiErrorResponse(
        String timestamp,
        int status,
        String code,
        String message,
        String traceId,
        @JsonInclude(JsonInclude.Include.ALWAYS)
        List<String> details
) {
}
