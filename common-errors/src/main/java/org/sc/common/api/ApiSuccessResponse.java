package org.sc.common.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;

import java.time.Instant;

/**
 * Standard JSON envelope for successful REST responses across servlet services.
 * <p>Field order: {@code status}, {@code code}, {@code timestamp}, {@code data}, {@code message} (last; omitted when null).
 */
@JsonPropertyOrder({"status", "code", "timestamp", "data", "message"})
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiSuccessResponse<T>(
        int status,
        String code,
        String timestamp,
        T data,
        String message
) {
    public static <T> ApiSuccessResponse<T> of(int httpStatus, String code, String message, T data) {
        return new ApiSuccessResponse<>(
                httpStatus,
                code,
                Instant.now().toString(),
                data,
                message);
    }
}
